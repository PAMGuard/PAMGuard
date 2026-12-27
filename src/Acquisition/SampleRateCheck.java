package Acquisition;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javax.sound.sampled.AudioInputStream;

import Acquisition.pamAudio.PamAudioFileManager;
import PamController.pamWizard.SoundFileSummary;

/**
 * Checks whether a selection of sound files contains more than one sample rate,
 * so that the user can be asked if that is what they intended.
 * <p>
 * Added 2026-12-27 for issue 281.
 */
public class SampleRateCheck {

	/**
	 * Reads the sample rate of a file.
	 */
	public interface RateReader {
		/**
		 * @return the sample rate in Hz, or zero or less if it isn't known.
		 */
		float readSampleRate(File file) throws Exception;
	}

	/**
	 * The sample rates found in a selection.
	 */
	public static class Result {

		private final float minRate;

		private final float maxRate;

		private final int unknownFiles;

		private Result(float minRate, float maxRate, int unknownFiles) {
			this.minRate = minRate;
			this.maxRate = maxRate;
			this.unknownFiles = unknownFiles;
		}

		/**
		 * @return true if at least two different sample rates were found. Files with
		 * an unknown rate don't count.
		 */
		public boolean isMixed() {
			return minRate < maxRate;
		}

		public int getUnknownFiles() {
			return unknownFiles;
		}

		/**
		 * Get the text of the question for the user.
		 * @param mergeFiles true if the option to merge contiguous files is selected
		 * @return question text.
		 */
		public String getQuestion(boolean mergeFiles) {
			StringBuilder text = new StringBuilder();
			text.append(String.format("The selected files have different sample rates, from %s to %s.\n",
					SoundFileSummary.formatRate(minRate), SoundFileSummary.formatRate(maxRate)));
			if (unknownFiles > 0) {
				text.append(String.format("The sample rate of %d %s could not be checked.\n",
						unknownFiles, unknownFiles == 1 ? "file" : "files"));
			}
			if (mergeFiles) {
				text.append("\"Merge contiguous files\" is selected. Please check that this is what you want.\n");
			}
			text.append("\nDo you want to use all of these files?\n");
			text.append("Select No to return to the settings.");
			return text.toString();
		}
	}

	/**
	 * Get the distinct files in a list. HARP files are listed once for each
	 * section of the file, but only need to be checked once.
	 */
	public static List<File> distinctFiles(List<? extends File> files) {
		LinkedHashMap<String, File> distinct = new LinkedHashMap<>();
		for (File file : files) {
			distinct.putIfAbsent(file.getAbsolutePath(), file);
		}
		return new ArrayList<>(distinct.values());
	}

	/**
	 * Can the sample rate be found just by reading the start of the file? Opening a sud
	 * file for the first time makes an index of the entire file and writes it to
	 * disk, which is too much to do for a warning.
	 */
	public static boolean canCheck(File file) {
		return !file.getName().toLowerCase().endsWith(".sud");
	}

	/**
	 * Is it possible that these files could be found to have different rates?
	 */
	public static boolean isWorthScanning(List<File> files) {
		return files.stream().filter(SampleRateCheck::canCheck).limit(2).count() == 2;
	}

	/**
	 * Read the sample rates of a list of files. This reads from disk, so must not
	 * be called from the AWT event thread.
	 * @param files files to check
	 * @param reader reads the rate of a single file
	 * @param cancelled returns true if the check is no longer needed
	 * @param progress told the number of files checked so far
	 * @return sample rates found, or null if the check was cancelled.
	 */
	public static Result scan(List<File> files, RateReader reader, BooleanSupplier cancelled, IntConsumer progress) {
		float minRate = Float.MAX_VALUE;
		float maxRate = 0;
		int unknown = 0;
		int done = 0;
		for (File file : files) {
			if (cancelled.getAsBoolean()) {
				return null;
			}
			float rate = 0;
			if (canCheck(file)) {
				try {
					rate = reader.readSampleRate(file);
				}
				catch (Exception e) {
					/*
					 * A corrupt header can give any exception. The rate of this one file is not
					 * known. Errors, such as running out of memory, are not caught, so end the scan.
					 */
					System.err.println("Unable to check sample rate of " + file.getName() + ": " + e);
				}
			}
			if (rate > 0 && rate < Float.POSITIVE_INFINITY) {
				minRate = Math.min(minRate, rate);
				maxRate = Math.max(maxRate, rate);
			}
			else {
				unknown++;
			}
			progress.accept(++done);
		}
		return new Result(minRate, maxRate, unknown);
	}

	/**
	 * Read the sample rate from a file, using the same reader that is used to process it.
	 */
	public static float readSampleRate(File file) throws Exception {
		try (AudioInputStream stream = PamAudioFileManager.getInstance().getAudioInputStream(file)) {
			return stream == null ? 0 : stream.getFormat().getSampleRate();
		}
	}

	/**
	 * Decide if a selection can be accepted. Nothing is remembered from earlier decisions.
	 * @param listReady returns true while the list of files is complete and is for
	 * the current selection
	 * @param scan gets the sample rates, or null if the check failed or was cancelled
	 * @param question asks the user about mixed rates. Only called if there are some.
	 * @return true to accept the selection, false to return to the settings.
	 */
	public static boolean accept(BooleanSupplier listReady, Supplier<Result> scan, Predicate<Result> question) {
		if (!listReady.getAsBoolean()) {
			return false;
		}
		Result result = scan.get();
		if (result == null) {
			return false;
		}
		if (result.isMixed() && !question.test(result)) {
			return false;
		}
		// the list could have been replaced while waiting for the scan or the user
		return listReady.getAsBoolean();
	}
}
