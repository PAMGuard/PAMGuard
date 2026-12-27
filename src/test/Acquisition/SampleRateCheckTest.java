package test.Acquisition;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import Acquisition.FolderInputParameters;
import Acquisition.FolderListTracker;
import Acquisition.SampleRateCheck;
import Acquisition.SampleRateCheck.RateReader;
import Acquisition.SampleRateCheck.Result;
import Acquisition.SavedFolderParameters;
import Acquisition.pamAudio.PamAudioFileManager;
import PamController.PamConfiguration;
import PamController.PamController;
import PamController.PamSettingManager;
import PamUtils.PamFileFilter;
import PamUtils.worker.PamWorkWrapper;
import PamUtils.worker.PamWorker;
import PamUtils.worker.filelist.FileListData;
import PamUtils.worker.filelist.FileListUser;
import PamUtils.worker.filelist.FileListWorker;

/**
 * Tests the check for different sample rates in a selection of sound files, and the
 * parts that deal with failed and cancelled selections. Most of the files don't exist and
 * have made up formats. The others are short and silent.
 * <p>
 * Added 2026-12-27 for issue 281.
 */
public class SampleRateCheckTest {

	private static List<File> files(String... names) {
		List<File> files = new ArrayList<>();
		for (String name : names) {
			files.add(new File(name));
		}
		return files;
	}

	private static Result scan(RateReader reader, String... names) {
		return SampleRateCheck.scan(files(names), reader, () -> false, n -> {});
	}

	/**
	 * Scan one file for each of the given rates.
	 */
	private static Result scanRates(float... rates) {
		String[] names = new String[rates.length];
		for (int i = 0; i < rates.length; i++) {
			names[i] = i + ".wav";
		}
		return scan(file -> rates[Integer.parseInt(file.getName().replace(".wav", ""))], names);
	}

	@Test
	public void differentRatesAreMixed() {
		assertTrue(scanRates(48000, 96000).isMixed());
		assertTrue(scanRates(96000, 48000, 96000).isMixed());
	}

	@Test
	public void sameRateIsNotMixed() {
		assertFalse(scanRates().isMixed());
		assertFalse(scanRates(48000).isMixed());
		assertFalse(scanRates(48000, 48000).isMixed());
	}

	@Test
	public void differentChannelsAreNotMixed() {
		AudioFormat mono = new AudioFormat(48000, 16, 1, true, false);
		AudioFormat stereo = new AudioFormat(48000, 16, 2, true, false);
		Result result = scan(file -> (file.getName().equals("mono.wav") ? mono : stereo).getSampleRate(),
				"mono.wav", "stereo.wav");
		assertFalse(result.isMixed());
	}

	@Test
	public void unknownRatesAreCountedButAreNotMixed() {
		Result result = scanRates(48000, 0, AudioSystem.NOT_SPECIFIED, Float.NaN);
		assertFalse(result.isMixed());
		assertEquals(3, result.getUnknownFiles());

		result = scanRates(0, 0);
		assertFalse(result.isMixed());
		assertEquals(2, result.getUnknownFiles());
	}

	@Test
	public void unreadableFilesDoNotStopTheScan() {
		Result result = scan(file -> {
			switch (file.getName()) {
			case "bad.wav":
				throw new IOException("bad file");
			case "corrupt.wav":
				throw new IllegalArgumentException("bad header");
			case "a.wav":
				return 48000;
			default:
				return 96000;
			}
		}, "bad.wav", "a.wav", "corrupt.wav", "b.wav");
		assertTrue(result.isMixed());
		assertEquals(2, result.getUnknownFiles());
	}

	@Test
	public void sudFilesAreNeverOpened() {
		Result result = scan(file -> {
			assertFalse(file.getName().toLowerCase().endsWith(".sud"), file.getName());
			return 48000;
		}, "a.sud", "b.wav", "c.SUD");
		assertEquals(2, result.getUnknownFiles());
		assertFalse(SampleRateCheck.isWorthScanning(files("a.sud", "b.sud", "c.wav")));
		assertTrue(SampleRateCheck.isWorthScanning(files("a.sud", "b.wav", "c.flac")));
	}

	@Test
	public void repeatedFilesAreCheckedOnce() {
		assertEquals(files("b.x.wav", "a.wav"),
				SampleRateCheck.distinctFiles(files("b.x.wav", "b.x.wav", "a.wav", "b.x.wav")));
	}

	@Test
	public void cancelledScanHasNoResult() {
		AtomicInteger nRead = new AtomicInteger();
		Result result = SampleRateCheck.scan(files("a.wav", "b.wav", "c.wav"), file -> {
			nRead.incrementAndGet();
			return 48000;
		}, () -> nRead.get() == 1, n -> {});
		assertNull(result);
		assertEquals(1, nRead.get());
	}

	@Test
	public void questionDescribesTheSelection() {
		String text = scanRates(96000, 48000).getQuestion(false);
		assertTrue(text.contains("from 48 kHz to 96 kHz"), text);
		assertFalse(text.contains("could not be checked"), text);
		assertFalse(text.contains("Merge"), text);

		text = scanRates(96000, 48000, 0).getQuestion(true);
		assertTrue(text.contains("1 file could not be checked"), text);
		assertTrue(text.contains("Merge contiguous files"), text);
	}

	@Test
	public void acceptOnlyAsksAboutMixedRates() {
		assertTrue(SampleRateCheck.accept(() -> true, () -> scanRates(48000, 48000, 0),
				result -> fail("should not ask")));
		assertTrue(SampleRateCheck.accept(() -> true, () -> scanRates(48000, 96000), result -> true));
		assertFalse(SampleRateCheck.accept(() -> true, () -> scanRates(48000, 96000), result -> false));
	}

	@Test
	public void acceptAsksEveryTime() {
		AtomicInteger nAsked = new AtomicInteger();
		for (int i = 0; i < 2; i++) {
			SampleRateCheck.accept(() -> true, () -> scanRates(48000, 96000), result -> {
				nAsked.incrementAndGet();
				return true;
			});
		}
		assertEquals(2, nAsked.get());
	}

	@Test
	public void unfinishedChecksAreNotAccepted() {
		// list not ready
		assertFalse(SampleRateCheck.accept(() -> false, () -> fail("should not scan"),
				result -> fail("should not ask")));
		// progress dialog closed
		assertFalse(SampleRateCheck.accept(() -> true, () -> null, result -> fail("should not ask")));
	}

	@Test
	public void listReplacedDuringCheckIsNotAccepted() {
		AtomicBoolean ready = new AtomicBoolean(true);
		assertFalse(SampleRateCheck.accept(ready::get, () -> {
			ready.set(false);
			return scanRates(48000, 48000);
		}, result -> fail("should not ask")));

		ready.set(true);
		assertFalse(SampleRateCheck.accept(ready::get, () -> scanRates(48000, 96000), result -> {
			ready.set(false);
			return true;
		}));
	}

	@Test
	public void onlyTheLatestListingIsReady() {
		String[] a = {"A"};
		String[] b = {"B"};
		FolderListTracker tracker = new FolderListTracker();
		assertNull(tracker.getCurrent());

		// select A, then B, then A again before the first listing of A has finished.
		FolderListTracker.Listing firstA = tracker.begin(a, true);
		FolderListTracker.Listing onlyB = tracker.begin(b, true);
		FolderListTracker.Listing secondA = tracker.begin(a, true);
		tracker.finish(firstA);
		tracker.finish(onlyB);
		assertFalse(tracker.isCurrent(firstA));
		assertFalse(tracker.isReady(firstA));
		assertFalse(tracker.isReady(secondA));
		assertFalse(tracker.canReuse(a, true));

		tracker.finish(secondA);
		assertTrue(tracker.isReady(secondA));
		assertTrue(tracker.canReuse(new String[] {"A"}, true));
		assertFalse(tracker.canReuse(a, false));
		assertFalse(tracker.canReuse(b, true));
	}

	@Test
	public void failedListingDoesNotBlockTheNextOne() {
		FolderListTracker tracker = new FolderListTracker();
		tracker.begin(new String[] {"A"}, true); // never finishes
		assertFalse(tracker.canReuse(new String[] {"A"}, true));
		FolderListTracker.Listing retry = tracker.begin(new String[] {"A"}, true);
		tracker.finish(retry);
		assertTrue(tracker.isReady(retry));
	}

	@Test
	public void silentWavFiles(@TempDir Path folder) throws IOException {
		createFileManager();
		File mono48 = writeSilence(folder, "mono48.wav", 48000, 1);
		File stereo48 = writeSilence(folder, "stereo48.wav", 48000, 2);
		File mono96 = writeSilence(folder, "mono96.wav", 96000, 1);
		File bad = folder.resolve("bad.wav").toFile();
		byte[] text = new byte[100];
		Arrays.fill(text, (byte) 'x');
		Files.write(bad.toPath(), text);

		assertFalse(scanWavFiles(mono48, stereo48).isMixed());
		assertEquals(0, scanWavFiles(mono48, stereo48).getUnknownFiles());

		Result mixed = scanWavFiles(mono48, mono96);
		assertTrue(mixed.isMixed());
		assertEquals(0, mixed.getUnknownFiles());
		assertTrue(mixed.getQuestion(false).contains("from 48 kHz to 96 kHz"));

		Result unreadable = scanWavFiles(mono48, bad);
		assertFalse(unreadable.isMixed());
		assertEquals(1, unreadable.getUnknownFiles());
	}

	/**
	 * The sud file loader registers its settings when the file manager is created, so there
	 * has to be a configuration to hold them. PAMGuard isn't running, so make a temporary one.
	 */
	private static void createFileManager() {
		if (PamController.getInstance() != null) {
			PamAudioFileManager.getInstance();
			return;
		}
		PamSettingManager settingManager = PamSettingManager.getInstance();
		PamConfiguration oldConfiguration = settingManager.getSecondaryConfiguration();
		settingManager.setSecondaryConfiguration(new PamConfiguration());
		try {
			PamAudioFileManager.getInstance();
		}
		finally {
			settingManager.setSecondaryConfiguration(oldConfiguration);
		}
	}

	private static Result scanWavFiles(File... files) {
		return SampleRateCheck.scan(Arrays.asList(files), SampleRateCheck::readSampleRate, () -> false, n -> {});
	}

	private static File writeSilence(Path folder, String name, float sampleRate, int channels) throws IOException {
		int frames = 480;
		AudioFormat format = new AudioFormat(sampleRate, 16, channels, true, false);
		byte[] silence = new byte[frames * format.getFrameSize()];
		File file = folder.resolve(name).toFile();
		try (AudioInputStream stream = new AudioInputStream(new ByteArrayInputStream(silence), format, frames)) {
			AudioSystem.write(stream, AudioFileFormat.Type.WAVE, file);
		}
		return file;
	}

	/**
	 * An error is not the same as an unreadable file. It must end the scan, and must not
	 * let the selection through. The error is made here, no memory is used up.
	 */
	@Test
	public void errorEndsTheScan() {
		AtomicInteger nRead = new AtomicInteger();
		RateReader reader = file -> {
			if (nRead.incrementAndGet() == 2) {
				throw new OutOfMemoryError("synthetic error for test");
			}
			return 48000;
		};
		assertThrows(OutOfMemoryError.class, () -> scan(reader, "a.wav", "b.wav", "c.wav"));
		assertEquals(2, nRead.get());
	}

	/**
	 * Run a scan which has an error in the same worker that is used by the dialog, but
	 * without the progress window.
	 */
	@Test
	public void errorInWorkerIsNotAccepted() throws Exception {
		AtomicInteger nRead = new AtomicInteger();
		CompletableFuture<Boolean> hasResult = new CompletableFuture<>();
		new PamWorker<Result>(new PamWorkWrapper<Result>() {
			@Override
			public Result runBackgroundTask(PamWorker<Result> pamWorker) {
				return scan(file -> {
					if (nRead.incrementAndGet() == 2) {
						throw new OutOfMemoryError("synthetic error for test");
					}
					return 48000;
				}, "a.wav", "b.wav", "c.wav");
			}

			@Override
			public void taskFinished(Result result) {
				hasResult.complete(result != null);
			}
		}).start();
		assertFalse(hasResult.get(20, TimeUnit.SECONDS));
		assertEquals(2, nRead.get());
		// null is what the dialog then gives to accept.
		assertFalse(SampleRateCheck.accept(() -> true, () -> null, result -> fail("should not ask")));
	}

	@Test
	public void failedListingIsReported() throws Exception {
		assertEquals("failed", runFileList(() -> {
			throw new IllegalStateException("synthetic exception for test");
		}));
		assertEquals("failed", runFileList(() -> {
			throw new InternalError("synthetic error for test");
		}));
		assertEquals("listed", runFileList(() -> {}));
	}

	/**
	 * Run a file list worker without its progress window.
	 * @param lastTask runs in the worker thread at the end of the listing
	 * @return which of the callbacks was used.
	 */
	private static String runFileList(Runnable lastTask) throws Exception {
		CompletableFuture<String> outcome = new CompletableFuture<>();
		FileListUser<File> user = new FileListUser<File>() {
			@Override
			public void newFileList(FileListData<File> fileListData) {
				outcome.complete("listed");
			}

			@Override
			public void fileListFailed() {
				outcome.complete("failed");
			}
		};
		FileListWorker<File> worker = new FileListWorker<File>(user, new PamFileFilter("Test files", ".wav")) {
			@Override
			public File createFile(File baseFile) {
				return baseFile;
			}

			@Override
			public void finaliseFileList(PamWorker<FileListData<File>> pamWorker, FileListData<File> newFileList) {
				lastTask.run();
			}
		};
		worker.makeFileListProcess(new String[0], false, false).start();
		return outcome.get(20, TimeUnit.SECONDS);
	}

	@Test
	public void failedListingIsNeverReady() {
		String[] a = {"A"};
		FolderListTracker tracker = new FolderListTracker();
		FolderListTracker.Listing listing = tracker.begin(a, true);
		assertFalse(tracker.hasFailed(listing)); // still running
		tracker.fail(listing);
		assertTrue(tracker.hasFailed(listing));
		assertFalse(tracker.isReady(listing));
		assertFalse(tracker.canReuse(a, true));

		// the same files can be selected again, and an old failure doesn't affect them
		FolderListTracker.Listing retry = tracker.begin(a, true);
		assertFalse(tracker.hasFailed(retry));
		tracker.finish(retry);
		tracker.fail(listing);
		assertTrue(tracker.isReady(retry));

		// a finished list can fail if it's used again
		tracker.fail(retry);
		assertFalse(tracker.isReady(retry));
		assertTrue(tracker.hasFailed(retry));

		// and is ready again if it's then used successfully
		tracker.finish(retry);
		assertTrue(tracker.isReady(retry));
		assertFalse(tracker.hasFailed(retry));
	}

	@Test
	public void restoredListingReplacesLaterOnes() {
		String[] a = {"A"};
		FolderListTracker tracker = new FolderListTracker();
		FolderListTracker.Listing approved = tracker.begin(a, true);
		tracker.finish(approved);

		FolderListTracker.Listing rejected = tracker.begin(new String[] {"B"}, true);
		tracker.restore(approved);
		tracker.finish(rejected); // late result
		assertFalse(tracker.isCurrent(rejected));
		assertFalse(tracker.isReady(rejected));
		assertTrue(tracker.isReady(approved));
		assertTrue(tracker.canReuse(a, true));

		// nothing had been selected before the dialog was opened
		tracker.restore(null);
		assertNull(tracker.getCurrent());
		assertFalse(tracker.isCurrent(approved));
		assertFalse(tracker.isReady(null));
		assertFalse(tracker.hasFailed(null));
		assertFalse(tracker.canReuse(a, true));
	}

	@Test
	public void savedParametersAreRestored() {
		FolderInputParameters params = new FolderInputParameters("Test");
		ArrayList<String> recentFiles = params.recentFiles;
		recentFiles.add("A1.wav");
		recentFiles.add("old");
		params.setSelectedFiles(new String[] {"A1.wav", "A2.wav"});
		params.subFolders = false;
		params.mergeFiles = true;
		params.repeatLoop = true;
		params.skipStartFileTime = 1500;

		SavedFolderParameters saved = new SavedFolderParameters(params);
		changeEverything(params);
		saved.restore();

		assertSame(recentFiles, params.recentFiles);
		assertEquals(Arrays.asList("A1.wav", "old"), params.recentFiles);
		assertArrayEquals(new String[] {"A1.wav", "A2.wav"}, params.getSelectedFiles());
		assertFalse(params.subFolders);
		assertTrue(params.mergeFiles);
		assertTrue(params.repeatLoop);
		assertEquals(1500, params.skipStartFileTime);
	}

	@Test
	public void emptyParametersAreRestored() {
		FolderInputParameters params = new FolderInputParameters("Test");
		SavedFolderParameters saved = new SavedFolderParameters(params);
		changeEverything(params);
		saved.restore();
		assertTrue(params.recentFiles.isEmpty());
		assertNull(params.getSelectedFiles());
		assertTrue(params.subFolders);
		assertFalse(params.mergeFiles);
		assertFalse(params.repeatLoop);
		assertEquals(0, params.skipStartFileTime);
	}

	private static void changeEverything(FolderInputParameters params) {
		params.recentFiles.add(0, "B");
		params.setSelectedFiles(new String[] {"B"});
		params.subFolders = !params.subFolders;
		params.mergeFiles = !params.mergeFiles;
		params.repeatLoop = !params.repeatLoop;
		params.skipStartFileTime += 1000;
	}
}
