package Acquisition;

import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.TitledBorder;

import Acquisition.filedate.FileDateDialogStrip;
import Acquisition.filetypes.SoundFileType;
import Acquisition.layoutFX.AcquisitionPaneFX;
import Acquisition.layoutFX.DAQSettingsPane;
import Acquisition.layoutFX.FolderInputPane;
import Acquisition.pamAudio.PamAudioFileFilter;
import Acquisition.pamAudio.PamAudioFileLoader;
import Acquisition.pamAudio.PamAudioFileManager;
import PamController.DataInputStore;
import PamController.InputStoreInfo;
import PamController.PamControlledUnitSettings;
import PamController.PamController;
import PamController.PamGUIManager;
import PamController.PamSettings;
import PamUtils.PamCalendar;
import PamUtils.PamFileChooser;
import PamUtils.PamFileFilter;
import PamUtils.worker.PamWorkMonitor;
import PamUtils.worker.PamWorkProgressMessage;
import PamUtils.worker.PamWorkWrapper;
import PamUtils.worker.PamWorker;
import PamUtils.worker.filelist.FileListData;
import PamUtils.worker.filelist.WavFileType;
import PamUtils.worker.filelist.WavListUser;
import PamUtils.worker.filelist.WavListWorker;
import PamView.dialog.PamDialog;
import PamView.dialog.PamGridBagContraints;
import PamView.dialog.PamLabel;
import PamView.dialog.warn.WarnOnce;
import PamView.panel.PamPanel;
import PamView.panel.PamProgressBar;
import PamguardMVC.debug.Debug;
import javafx.application.Platform;
import pamguard.GlobalArguments;

/**
 * Read multiple files in sequence. Options exist to either pause and
 * restart analysis after each file, or to merge files into one long
 * continuous sound stream.
 * <p>
 * Modified 2026-12-27 for issue 281: ask the user to confirm a selection of files
 * with different sample rates, and go back to the previous selection if the dialog is
 * cancelled (Swing dialog only).
 *
 * @author Doug Gillespie
 *
 */
public class FolderInputSystem extends FileInputSystem implements PamSettings, DataInputStore {

	//	Timer timer;
	public static final String daqType = "File Folder Acquisition System";

	public static final String sysType = "Audio file folder or multiple files";

	private boolean running = false;

	protected ArrayList<WavFileType> allFiles = new ArrayList<>();

	protected int currentFileIndex;

	private PamFileFilter audioFileFilter = getFolderFileFilter();

	private Timer newFileTimer;

	private JCheckBox subFolders, mergeFiles;

	private JButton checkFiles;

	protected long eta = -1;

	private FolderInputParameters folderInputParameters;

	public static final String GlobalWavFolderArg = "-wavfilefolder";
	
	public static final String GlobalWavPrefixArg = "-recording.Prefix";


	/**
	 * Text field for skipping initial few seconds of a file.
	 */
	private JTextField skipSecondsField;

	/**
	 * Panel which shows bespoke settings for certain audio loaders. Contains nothing
	 * if the audio loader has no settings or no file is selected.
	 */
	protected PamPanel audioLoaderHolder;


	@Override
	public boolean runFileAnalysis() {
		currentFileStart = System.currentTimeMillis();
		/**
		 * Here, need to handle restarts if we've stopped and are restarting. 
		 * There are two things to do. 1 identify correct file for processing based
		 * on currentAnalysisTime, then if necessary, skip part of that first file. 
		 * 
		 * The behaviour of this is a bit (OK, very) weird since it's basically looking for 
		 * a file that ends later than the current end time and it always backs up one before
		 * starting. I can't remember why this is. However, if there is a corrupt file that
		 * has a null audioformat, it's going to go back one if we're not careful and start
		 * to repeat the same file again and again. 
		 */
		if (currentFileIndex > 0) {
			//			currentFileIndex--; // shouldn't ever need to go back more than one.  
		}
		millisToSkip = 0;
		long fileStart = 0, fileEnd = 0;
		if (currentAnalysisTime > 0) {
			for (int i = currentFileIndex; i < allFiles.size(); i++) {
				WavFileType aF = allFiles.get(i);
				AudioFormat audioformat = aF.getAudioFormat(aF, null);
				if (audioformat == null) {
					System.out.printf("Error in audio file %s: no AudioFormat available\n", aF.toString());
					/* continue rather than break so we don't get stuck in a loop. But be careful, because if
					 * this is the last file, then currentFile will never be set, so will be at one less than
					 * we started with, so will start repeating the last two good files !
					 */
					currentFileIndex = i; // as a minimum !!!
					if (i == allFiles.size()-1) {
						// we're at the end. Last file is corrupt. Need to stop. 
						return false;
					}
					continue; 
				}
				fileStart = getFileStartTime(aF);
				fileEnd = fileStart + (long) (aF.getDurationInSeconds()*1000.);
				//				fileEnd = fileStart + getFileDuration(aF, aF);
				if (fileEnd > currentAnalysisTime + 2000) { // don't go 2s at end of file
					currentFileIndex = i; // set the correct file. 
					millisToSkip = currentAnalysisTime - fileStart; // how much of the file to skip.
					if (millisToSkip < 0) {
						// this is a normal gap in files. So start at the start of the file. 
						millisToSkip = 0;
						currentAnalysisTime = 0;
					}
					break;
				}
			}
		}
		return super.runFileAnalysis();
	}

	@Override
	public boolean prepareInputFile() {
		boolean ans = false;
		if (allFiles == null || allFiles.size() == 0) {
			WarnOnce.showWarning(acquisitionControl.getGuiFrame(), "Sound Files Warning",
					"No sound input files have been found in location " + folderInputParameters.getMostRecentFile(), WarnOnce.WARNING_MESSAGE);
			return false;
		}
		// allow for the file to be corrupt. 
		while (currentFileIndex < allFiles.size()) {
			ans = super.prepareInputFile();
			if (ans == true) {
				break;
			}
			else {
				currentFileIndex++;
			}
		}
		if (!ans && ++currentFileIndex < allFiles.size()) {
			System.out.println("Failed to open sound file. Try again with file " + allFiles.get(currentFileIndex).getName());
			/*
			 *  jumping striaght to the next file messes it up if it thinks the files
			 *  are continuous, so we HAVE to stop and restart.
			 */
			//			return prepareInputFile();
			PamController.getInstance().pamStop();
			PamController.getInstance().startLater(false);
		}
		return ans;
	}

	long currentFileStart;


	public FolderInputSystem(AcquisitionControl acquisitionControl) {
		super(acquisitionControl);
		if (folderInputParameters == null)
			setFolderInputParameters(new FolderInputParameters(getSystemType()));
		//		PamSettingManager.getInstance().registerSettings(this); //calling super already registers this in the FileInputSystem constructor
		//		checkComandLine();
		// don't do anything if this isn't the selected system

		/*
		 * Don't call makeSelFileList() here. It will get called when this system is selected. 
		 * makeSelFileList();
		 */
		newFileTimer = new Timer(1000, new RestartTimer());
		newFileTimer.setRepeats(false);
		
		checkComandLineFolder();
		//		timer = new Timer(1000, new TimerAction());
	}

	/**
	 * Check to see if acquisition source folder was set in the command line.
	 */
	private String[] checkComandLineFolder() {
		String globalFolder = GlobalArguments.getParam(GlobalWavFolderArg);
		System.out.println("Checking -wavfilefolder option: is " + globalFolder);
		if (globalFolder == null) {
			return null;
		}
		// see if it at least exists, though will we want to do this for Network folders ?
		File aFile = new File(globalFolder);
		if (!aFile.exists()) {
			System.err.printf("Command line wav folder \"%s\" does not exist", globalFolder);
			//			return null;
		}
		String[] selList = {globalFolder};
		// put this into the folderparameters so that it's held and comes up in Viewer
		folderInputParameters.setSelectedFiles(selList);
		//		folderInputParameters.setSelectedFiles(selList);
		// need to immediately make the allfiles list since it's about to get used by the reprocess manager
		// need to worry about how to wait for this since it's starting in a different thread.
		//makeSelFileList();
		return selList;
	}

	/**
	 * Restarts after a file has ended when processing multiple files.
	 * 27 Jan 2011 - this now reschedules in the AWT thread
	 * @author Doug Gillespie
	 *
	 */
	class RestartTimer implements ActionListener {

		@Override
		public void actionPerformed(ActionEvent e) {

			//			System.out.println("Restart later time action");
			newFileTimer.stop();
			PamController.getInstance().startLater(false); //don't save settings on restarts

		}

	}


	@Override
	protected JPanel createDaqDialogPanel() {
		JPanel p = new JPanel();
		p.setBorder(new TitledBorder("Select sound file folder or multiple files"));
		GridBagLayout layout = new GridBagLayout();
		layout.columnWidths = new int[]{100, 100, 10};
		p.setLayout(layout);
		GridBagConstraints constraints = new PamGridBagContraints();
		constraints.insets = new Insets(2,2,2,2);
		constraints.gridx = 0;
		constraints.gridy = 0;
		constraints.gridwidth = 3;
		constraints.fill = GridBagConstraints.HORIZONTAL;
		addComponent(p, fileNameCombo = new JComboBox(), constraints);
		fileNameCombo.addActionListener(this);
		fileNameCombo.setMinimumSize(new Dimension(30,2));
		fileNameCombo.addActionListener(new FileComboListener());
		constraints.gridx = 0;
		constraints.gridy = 1;
		constraints.gridwidth = 2;
		constraints.fill = GridBagConstraints.NONE;
		constraints.anchor = GridBagConstraints.WEST;
		addComponent(p, subFolders = new JCheckBox("Include sub folders"), constraints);
		subFolders.addActionListener((a)->{
			folderInputParameters.subFolders = subFolders.isSelected();
			if (folderInputParameters.getSelectedFiles()!=null) {
				makeSelFileList(folderInputParameters.getSelectedFiles());
			}
		});
		constraints.gridx = 2;
		constraints.gridy = 1;
		constraints.gridwidth = 1;
		constraints.anchor = GridBagConstraints.EAST;
		addComponent(p, fileSelect = new JButton("Select Folder or Files"), constraints);
		fileSelect.addActionListener(new FindAudioFolder());
		repeat = new JCheckBox("Repeat: At end of file list, start again");
		constraints.gridy++;
		constraints.gridx = 0;
		constraints.gridwidth = 3;
		constraints.anchor = GridBagConstraints.WEST;
		addComponent(p, repeat, constraints);
		constraints.gridy++;
		constraints.gridx = 0;
		constraints.gridwidth = 1;
		constraints.anchor = GridBagConstraints.WEST;
		//		constraints.gridy++;
		constraints.gridx = 0;
		constraints.anchor = GridBagConstraints.WEST;
		constraints.fill = GridBagConstraints.HORIZONTAL;
		constraints.gridwidth = 3;
		fileDateStrip = new FileDateDialogStrip(acquisitionControl.getFileDate(), acquisitionControl.getGuiFrame());
		p.add(fileDateStrip.getDialogComponent(), constraints);
		fileDateStrip.addObserver(this);
		//		addComponent(p, new JLabel("File date :"), constraints);
		//		constraints.gridx++;
		//		constraints.gridwidth = 2;
		//		constraints.fill = GridBagConstraints.HORIZONTAL;
		//		addComponent(p, fileDateText = new JTextField(), constraints);
		//		fileDateText.setEnabled(false);
		constraints.gridy++;
		constraints.gridx = 0;
		constraints.gridwidth = 2;
		constraints.fill = GridBagConstraints.NONE;
		constraints.anchor = GridBagConstraints.WEST;

		addComponent(p, mergeFiles = new JCheckBox("Merge contiguous files"), constraints);
		if (PamController.getInstance().getRunMode() == PamController.RUN_PAMVIEW) {
			constraints.gridx+=2;
			constraints.gridwidth = 1;
			addComponent(p, checkFiles = new JButton("Check File Headers..."), constraints);
			checkFiles.addActionListener(new CheckFiles());
		}

		//		if (SMRUEnable.isEnable()) {
		// no reason to hide this option from users.
		constraints.gridy++;
		constraints.gridx = 0;
		constraints.gridwidth = 1;

		//panel which allows the users to skip the first section of a file. 
		PamPanel skipPanel = new PamPanel(new GridBagLayout()); 

		constraints.insets = new Insets(0,0,0,5); 
		addComponent(skipPanel,  new JLabel("Skip initial "), constraints);
		constraints.gridx++;
		addComponent(skipPanel, skipSecondsField = new JTextField(4), constraints);
		constraints.gridx++;
		addComponent(skipPanel,  new JLabel("seconds"), constraints);
		constraints.anchor = GridBagConstraints.WEST;

		constraints.gridwidth = 3;
		constraints.gridx = 0; 
		addComponent(p,  skipPanel, constraints);	

		//panel to show bespoke settings for certain audio loaders.
		constraints.anchor = GridBagConstraints.WEST;
		constraints.gridx = 0;
		constraints.gridy++;
		constraints.gridwidth = 3;
		addComponent(p,  audioLoaderHolder = new PamPanel(), constraints);

		GridBagLayout layout2 = new GridBagLayout();
		audioLoaderHolder.setLayout(layout2);

		return p;
	}

	class FileComboListener implements ActionListener {
		@Override
		public void actionPerformed(ActionEvent arg0) {
			String fileName = (String) fileNameCombo.getSelectedItem();
			if (fileName != null) {
				//			System.out.println(fileName);
				String[] str = new String[1];
				str[0] = fileName;
				folderInputParameters.setSelectedFiles(str);
				makeSelFileList(str);
			}
		}
	}

	class CheckFiles implements ActionListener {
		@Override
		public void actionPerformed(ActionEvent arg0) {
			checkFileHeaders();
		}
	}




	/**
	 * Checks file length matched actual file data length and repairs if necessary.
	 */
	public void checkFileHeaders() {
		CheckWavFileHeaders.showDialog(acquisitionDialog, this);
	}


	class FindAudioFolder implements ActionListener {

		@Override
		public void actionPerformed(ActionEvent e) {

			selectFolder();

		}

	}

	@Override
	public void setSelected(boolean select) {
		super.setSelected(select);
		if (select) {
			makeSelFileList();
		}
	}

	/**
	 * Make a list of wav files within a folder. In some circumstances this can be a list
	 * of actual files in a folder. Also needs to handle the possibility of it using
	 * a globally set folder name.
	 * @return flag to indicate...nothing?
	 */
	public int makeSelFileList() {

		/**
		 * This is only for real time operation. In Viewer mode, the list is entirely
		 * handled in the OfflinefileServer object. 
		 */
		if (acquisitionControl.isViewer()) {
			return 0;
		}

		String[] selection = checkComandLineFolder();

		if (selection == null) {
			if (fileInputParameters.recentFiles == null || fileInputParameters.recentFiles.size() < 1) {
				return 0;
			}
			selection = folderInputParameters.getSelectedFiles();
		}
		if (selection == null) {
			return 0;
		}
		//		if (selection.length > 0) {
		//			System.out.println("FolderInputSystem.makeSelFileList(): Searching for sound files in " + selection[0]);
		//		}
		return makeSelFileList(selection);
	}

	/**
	 * Make a list of wav files within a folder.
	 * @param rootList
	 * @return
	 */
	public int makeSelFileList(String[] rootList) {
		//		File[] selectedFiles = folderInputParameters.getSelectedFiles();
		//		if (selectedFiles.length == 1 && selectedFiles[0].isDirectory()) {
		//		String folderName = fileInputParameters.recentFiles.get(0);

		//Swing calls a dialog with progress bar from the wavListWorker
		if (acquisitionControl.isViewer()) {
			return 0;
		}
		wavListStart = System.currentTimeMillis();

		if (folderInputPane==null) {

			//need to make sure this is dynamically set - following means that the dialog will work
			//with whatever has been set by the user but if cancel is pressed settings will still revert.
			boolean useSubFolders = false;
			//			if (subFolders!=null) {
			//				useSubFolders = subFolders.isSelected();
			//			}
			//			else {
			useSubFolders = folderInputParameters.subFolders;
			//			}
			if (PamGUIManager.getGUIType() == PamGUIManager.NOGUI) {
				/*
				 * Headless operation: catalogue the files synchronously so that allFiles
				 * is complete before -autostart tries to prepare the acquisition. The
				 * threaded version races the automatic start and loses on slow (e.g.
				 * network mounted) file systems, aborting the run with
				 * "No sound input files have been found".
				 */
				wavListWorker.startFileListProcessSync(rootList, useSubFolders, true);
			}
			else if (PamGUIManager.isSwing()) {
				startSwingFileList(rootList, useSubFolders);
			}
			else {
				//FX, before the FX settings pane has been created
				wavListWorker.startFileListProcess(PamController.getMainFrame(), rootList,
						useSubFolders, true);
			}
		}
		else {
			//FX system
			wavListWorker.setLoadAudioInfo(true); //need to load sample rate for each file because FX GUI wants this to show in table.


			PamWorker<FileListData<WavFileType>> worker = wavListWorker.makeFileListProcess(rootList, folderInputParameters.subFolders, true);

			wavListWorker.setWavLoadListener((message, progress)->{
				if (message!=null) {
					Platform.runLater(()->{
						//show an update when loading a single file!
						worker.getPamWorkProgress().getMessageProperty().set(message);
					});
				}
			});

			//pass the worker to the folder input pane so it can show progress.
			folderInputPane.setFileWorker(worker);

			System.out.println("FolderInputSystem: Starting makeFileListProcess: " + worker);

			if (worker!=null) worker.start();
		}

		return 0;
	}

	//	private int makeSelFileList(String fileOrFolder) {
	//		File[] file = new File[1];
	//		file[0] = new File(fileOrFolder);
	//		return makeSelFileList(file);
	//
	//	}
	//
	//	public int makeSelFileList(File[] fileList) {
	//
	//		allFiles.clear();
	//
	//		currentFile = 0;
	//
	//		if (fileInputParameters.recentFiles == null || fileInputParameters.recentFiles.size() < 1) return 0;
	//
	//		String folderName = fileInputParameters.recentFiles.get(0);
	//
	//		if (folderName == null) return 0;
	//
	//		File currentFolder = new File(folderName);
	//
	//		for (int i = 0; i < fileList.length; i++) {
	//			if (fileList[i].isDirectory()) {
	//				addFolderFiles(currentFolder);
	//			}
	//			else if (fileList[i].isFile() && !fileList[i].isHidden()) {
	//				allFiles.add(fileList[i]);
	//			}
	//		}
	//
	//		if (allFiles.size() > 0) {
	//
	//		}
	//		folderProgress.setMinimum(0);
	//		folderProgress.setMaximum(allFiles.size());
	//		folderProgress.setValue(0);
	//
	//		Collections.sort(allFiles);
	//
	//		return allFiles.size();
	//
	//	}
	//
	//	void addFolderFiles(File folder) {
	//		File[] files = folder.listFiles(getFolderFileFilter());
	//		if (files == null) return;
	//		boolean includeSubFolders = folderInputParameters.subFolders;
	//		File file;
	//		for (int i = 0; i < files.length; i++) {
	//			file = files[i];
	//			if (file.isDirectory() && includeSubFolders) {
	////				System.out.println(file.getAbsoluteFile());
	//				addFolderFiles(file.getAbsoluteFile());
	//			}
	//			else if (file.isFile()) {
	//				allFiles.add(file);
	//			}
	//		}
	//	}

	public PamFileFilter getFolderFileFilter() {
		PamAudioFileFilter filter = new PamAudioFileFilter();
		filter.setAcceptFolders(true);
		return filter;
	}

	protected void selectFolder() {
		JFileChooser fc = null;
		/*
		 * Revert to standard JFileChooser since whatever I did in PamFilechooser 
		 * messed things up and it doubled the last folder name. 
		 */
		if (fc == null) {
			fc = new JFileChooser();
			fc.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
			fc.setMultiSelectionEnabled(true);
			fc.setFileFilter(getFolderFileFilter());
		}

		if (fileNameCombo.getSelectedIndex() >= 0) {
			File selFile = new File(fileNameCombo.getSelectedItem().toString());
			fc.setCurrentDirectory(selFile);
		}

		File[] files = folderInputParameters.getSelectedFileFiles();
		if (files != null) {
			fc.setSelectedFiles(files);
		}

		int ans = fc.showDialog(null, "Select files and folders");

		if (ans == JFileChooser.APPROVE_OPTION) {
			/*
			 * if it's a single directory that's been selected, then
			 * set that with setNewFile. If multiple files and directories
			 * are accepted, select the parent directory of all of them.
			 */
			files = fc.getSelectedFiles();
			if (files.length <= 0) return;
			else if (files.length == 1) {
				setNewFile(fc.getSelectedFile().toString());
			}
			else {
				// take the folder name from the first file
				File aFile = files[0];
				setNewFile(aFile.getAbsolutePath());
			}


			/*
			 *  The file chooser is returning sub classes of File which are not
			 *  serialisable, so we can't use them. We need to convert their
			 *  names to strings, which can be safely serialized. This will
			 *  all happen in FolderInputParameters.
			 */
			folderInputParameters.setSelectedFiles(fc.getSelectedFiles());

			makeSelFileList();
			//			makeSelFileList(fc.getSelectedFiles());
		}
	}

	public String getCurrentFolder() {
		if (folderInputParameters.recentFiles.size() == 0) {
			return null;
		}
		return folderInputParameters.recentFiles.get(0);
	}

	long wavListStart;

	/**
	 * Creates a list of wav files.
	 */
	WavListWorker wavListWorker = new WavListWorker(new WavListReceiver());

	private class WavListReceiver implements WavListUser {

		@Override
		public void newFileList(FileListData<WavFileType> fileListData) {
			FolderInputSystem.this.newFileList(fileListData);
		}

	}

	/**
	 * Keeps track of the current file listing in the Swing GUI.
	 */
	private final FolderListTracker listTracker = new FolderListTracker();

	/**
	 * Worker for the current file listing in the Swing GUI.
	 */
	private WavListWorker swingListWorker;

	/**
	 * Start listing files for the Swing GUI. Each new selection has its own worker, so that
	 * a listing which is still running for an earlier selection can't be mistaken for it.
	 * @param rootList files and folders to list
	 * @param useSubFolders include sub folders
	 */
	private void startSwingFileList(String[] rootList, boolean useSubFolders) {
		if (!listTracker.canReuse(rootList, useSubFolders)) {
			FolderListTracker.Listing listing = listTracker.begin(rootList, useSubFolders);
			swingListWorker = new WavListWorker(new WavListUser() {
				@Override
				public void newFileList(FileListData<WavFileType> fileListData) {
					useSwingFileList(listing, fileListData);
				}

				@Override
				public void fileListFailed() {
					listTracker.fail(listing);
				}
			});
		}
		FolderListTracker.Listing listing = listTracker.getCurrent();
		boolean started = false;
		try {
			// for an unchanged selection, the worker will send its existing list again.
			swingListWorker.startFileListProcess(PamController.getMainFrame(), rootList, useSubFolders, true);
			started = true;
		}
		finally {
			if (!started) {
				listTracker.fail(listing);
			}
		}
	}

	/**
	 * Use the files from a listing, unless something else has been selected since it started.
	 * @param listing the listing that the files are from
	 * @param fileListData list of files
	 */
	private void useSwingFileList(FolderListTracker.Listing listing, FileListData<WavFileType> fileListData) {
		if (savedSelection != null && savedSelection.listing == listing) {
			// even if it's still current, it will be needed if the dialog is cancelled later.
			savedSelection.lateFileList = fileListData;
		}
		if (!listTracker.isCurrent(listing)) {
			return;
		}
		boolean used = false;
		try {
			newFileList(fileListData);
			used = true;
		}
		finally {
			// anything thrown carries on up to the event thread, which will report it.
			if (used) {
				listTracker.finish(listing);
			}
			else {
				listTracker.fail(listing);
			}
		}
	}

	/**
	 * The selection from before the Swing dialog opened. Null when the dialog isn't open.
	 */
	private SavedSelection savedSelection;

	/**
	 * @return true if files are being selected with the Swing dialog, and not for the viewer.
	 */
	private boolean isSwingSelection() {
		return PamGUIManager.isSwing() && !acquisitionControl.isViewer();
	}

	/**
	 * Called before the Swing dialog puts anything into its controls. Selections take
	 * effect as soon as they are made, so remember what to go back to.
	 */
	void dialogOpening() {
		savedSelection = isSwingSelection() ? new SavedSelection() : null;
	}

	/**
	 * Called when the Swing dialog has closed.
	 * @param keepSelection true if OK was pressed, everything in the dialog was valid and
	 * this is the selected system. Otherwise go back to the earlier selection.
	 */
	void dialogClosed(boolean keepSelection) {
		SavedSelection saved = savedSelection;
		savedSelection = null;
		if (saved == null) {
			return;
		}
		if (keepSelection) {
			resetToStart(); // not done in dialogGetParams, since OK could still have been refused.
		}
		else {
			saved.restore();
		}
	}

	/**
	 * Everything that changes when files are selected in the Swing dialog. The position in
	 * the files is never put back, because processing can move on to the next file while
	 * the dialog is open.
	 */
	private class SavedSelection {

		private final SavedFolderParameters params = new SavedFolderParameters(folderInputParameters);

		private final FolderListTracker.Listing listing = listTracker.getCurrent();

		private final boolean listingReady = listTracker.isReady(listing);

		private final WavListWorker listWorker = swingListWorker;

		private final ArrayList<WavFileType> files = allFiles;

		private final List<SoundFileType> fileTypes = getSelectedFileTypes();

		// these four are only used to see if processing has moved on.
		private final int fileIndex = currentFileIndex;

		private final long analysisTime = currentAnalysisTime;

		private final long samplesRead = readFileSamples;

		private final AudioInputStream openStream = audioStream;

		private final long nFileSamples = fileSamples;

		private final int progressMinimum = folderProgress.getMinimum();

		private final int progressMaximum = folderProgress.getMaximum();

		private final int progressValue = folderProgress.getValue();

		private final String progressText = folderProgress.getString();

		/**
		 * Latest result of the remembered listing, if there has been one since the dialog
		 * opened. Only needed if the listing was still running at that time.
		 */
		private FileListData<WavFileType> lateFileList;

		/**
		 * @return true if any processing has happened since the dialog opened.
		 */
		private boolean hasMovedOn() {
			return currentFileIndex != fileIndex || currentAnalysisTime != analysisTime
					|| readFileSamples != samplesRead || audioStream != openStream;
		}

		private void restore() {
			params.restore();
			// from here on, results of listings started in the dialog will be ignored.
			listTracker.restore(listing);
			if (listingReady) {
				listTracker.finish(listing); // in case using it again in the dialog failed.
			}
			swingListWorker = listWorker;
			allFiles = files;
			setSelectedFileTypes(fileTypes);
			folderProgress.setMinimum(progressMinimum);
			folderProgress.setMaximum(progressMaximum);
			if (hasMovedOn()) {
				setFolderProgress(); // latest position, out of the restored number of files
			}
			else {
				fileSamples = nFileSamples;
				folderProgress.setValue(progressValue);
				folderProgress.setString(progressText);
			}
			if (!listingReady && lateFileList != null) {
				/*
				 * It finished while the dialog was open, so the remembered files are out of date.
				 * Use the new ones straight away, then update everything else that depends on them.
				 */
				lateFileList.sort();
				allFiles = lateFileList.getListCopy();
				SwingUtilities.invokeLater(() -> useSwingFileList(listing, lateFileList));
			}
			if (allFiles == null || allFiles.isEmpty()) {
				clearFileInformation();
			}
		}

		/**
		 * With no files to list, nothing else will clear these before the dialog is next shown.
		 */
		private void clearFileInformation() {
			if (fileDateStrip != null) {
				fileDateStrip.clearDate();
				fileDateStrip.setNfiles(" ");
			}
			if (audioLoaderHolder != null) {
				audioLoaderHolder.removeAll();
			}
		}
	}

	@Override
	public void interpretNewFile(WavFileType newFile) {
		if (newFile == null) {
			return;
		}
		/*
		 *  don't actually need to do anything ? Could make a new list, but do it from what's in the
		 *  folder parameters, not the file parameters. do nothing here, or it gets too complicated.
		 *  Call the search function from the file select part of the dialog.
		 */

		// test the new Wav list worker ...
		//		wavListStart = System.currentTimeMillis();
		//		wavListWorker.startFileListProcess(PamController.getMainFrame(), newFile, true, true);
		//		makeSelFileList(newFile);
	}

	/**
	 * Callback when the file list has completed it's background task.
	 * @param fileListData
	 */
	public  void newFileList(FileListData<WavFileType> fileListData) {

//		System.out.printf("FolderInputSystem: Wav list recieved with %d files after %d millis\n",
//				fileListData.getFileCount(), System.currentTimeMillis() - wavListStart);
		
		fileListData.sort();
		allFiles = fileListData.getListCopy();

		List<WavFileType> asList = allFiles;
		setSelectedFileTypes(acquisitionControl.soundFileTypes.getUsedTypes(allFiles));

		//set the date of the first file.
		setFileDateText();
		
		//set the number of files
		setFileNumberText();


		//set any bespoke options for the files to be loaded.
		setFileOptionPanel();

		// also open up the first file and get the sample rate and number of channels from it
		// and set these
		File file = getPreviewFile();
		if (file == null) return;
		AudioInputStream audioStream;


		/****Swing GUI stuff****/
		// a late list must not change the settings of another system that's now selected in the dialog
		if (file.isFile() && !file.isHidden() && acquisitionDialog != null
				&& (savedSelection == null || acquisitionDialog.getCurrentDaqSystem() == this)) {
			//Hidden files should not be used in analysis...
			try {
//				System.out.println("FolderInputSystem: Opening file for audio info: " + file.getName());
				audioStream = PamAudioFileManager.getInstance().getAudioInputStream(file);
				AudioFormat audioFormat = audioStream.getFormat();
				if (savedSelection == null) { // otherwise a file may be running, and this isn't it
					fileSamples = audioStream.getFrameLength();
				}
				acquisitionDialog.setSampleRate(audioFormat.getSampleRate());
				acquisitionDialog.setChannels(fudgeNumChannels(audioFormat.getChannels()));
				audioStream.close();
				//prevent the dialog from going nuts when components are resized. 
				acquisitionDialog.validate();
				acquisitionDialog.pack();
			}
			catch (Exception Ex) {
				//				Ex.printStackTrace();
				System.err.println("Error in file " + file.getAbsolutePath() + " " + Ex.getLocalizedMessage());
			}
		}

		// set the min and max of the folder progress bar
		folderProgress.setMinimum(0);
		folderProgress.setMaximum(allFiles.size());

		/****FX GUI stuff****/
		if (folderInputPane!=null) {
			Platform.runLater(()->{
				folderInputPane.newFileList(fileListData);
			});
		}
	}



	/**
	 * Fudge function so that the RonaInputsystem can always fudge the number
	 * of channels to be 7.
	 * @param nChannels
	 * @return
	 */
	protected int fudgeNumChannels(int nChannels) {
		return nChannels;
	}

	/**
	 * Set bespoke options for certain file types.
	 */
	public void setFileOptionPanel() {
		getDialogPanel(); // make sure panel is created

		audioLoaderHolder.removeAll();

		if (allFiles.size() > 0) {
			//Get all the audio file laoders that will be used for this list of files. Usually
			//just one but possible that there can be mixed files.
			ArrayList<PamAudioFileLoader> loaders = PamAudioFileManager.getInstance().getAudioFileLoaders(allFiles);

			GridBagConstraints constraints = new GridBagConstraints();
			constraints.gridx = 0;
			constraints.gridy = 0;
			for (PamAudioFileLoader loader : loaders) {
				if (loader.getSettingsPane()!=null) {
					//					System.out.println("ADD AUDIO PANEL: " +loader.getSettingsPane().getAudioLoaderPanel());
					//gridbag layout
					addComponent(audioLoaderHolder, loader.getSettingsPane().getAudioLoaderPanel(), constraints);
					loader.getSettingsPane().setParams();
					constraints.gridy++;
				}
			}
		}

	}

	/**
	 * Get the file to use for the sample rate, channels and date in the settings. While the
	 * Swing dialog is open this is the first file, since that's where processing starts after
	 * OK. The current position may be for a different list of files.
	 * @return file, or null if there isn't one.
	 */
	private WavFileType getPreviewFile() {
		if (savedSelection != null && allFiles != null && !allFiles.isEmpty()) {
			return allFiles.get(0);
		}
		return getCurrentFile();
	}

	/**
	 * Show the date of the first file in the dialog.
	 */
	public void setFileDateText() {
		if (PamGUIManager.getGUIType() == PamGUIManager.NOGUI) {
			// protect against is trying to display anything in nogui mode. 
			return;
		}
		if (allFiles.size() > 0) {
			long fileTime = getFileStartTime(getPreviewFile());
			//			fileDateText.setText(PamCalendar.formatDateTime(fileTime));
			getDialogPanel(); // make sure it's created
			if (fileDateStrip != null) {
				fileDateStrip.setDate(fileTime);
				fileDateStrip.setFormat(acquisitionControl.getFileDate().getFormat());
			}
		}
	}
	
	/**
	 * Set the number of files that have been loaded
	 * @param fileListData
	 */
	private void setFileNumberText() {
		if (fileDateStrip != null) {
			fileDateStrip.setNfiles(allFiles);		
		}
	}


	@Override
	public String getSystemType() {
		return sysType;
	}


	@Override
	public String getUnitType() {
		return daqType;
	}

	@Override
	public WavFileType getCurrentFile() {
		//System.out.println("All files: " +  allFiles);
		//		System.out.printf("Folder: getCurrentfile. on %d of %d\n", currentFile, allFiles.size());
		if (allFiles != null && allFiles.size() > currentFileIndex) {
			return allFiles.get(currentFileIndex);
		}
		return null;
	}
	
	/**
	 * Get the index of the current file being processed.
	 * @return the current file index (0-based).
	 */
	public int getCurrentFileIndex() {
		return currentFileIndex;
	}
	
	/**
	 * Get the total number of files to process.
	 * @return the total file count.
	 */
	public int getTotalFiles() {
		return allFiles == null ? 0 : allFiles.size();
	}

	//	private float currentSampleRate;

	@Override
	protected boolean openNextFile(long totalSamples) {
		boolean ans = false;
		if (!folderInputParameters.mergeFiles) return false;

		File latestFile = super.getCurrentFile();

		//		long currFileStart = 0;
		//		long currFileLength = 0;
		long currFileEnd = 0;
		if (currentFileIndex >= 0) {
			//			try {
			//				WavFileType currentWav = allFiles.get(currentFileIndex);
			//				currFileStart = getFileStartTime(currentWav);
			//				if (audioStream != null) {
			////					fileSamples = audioStream.getFrameLength();
			////					currFileLength = (long) (fileSamples * 1000 / audioStream.getFormat().getFrameRate());
			////					currFileLength = getFileDuration(getCurrentFile(), audioStream);
			//					currFileLength = (long) (currentWav.getDurationInSeconds() * 1000.);
			//					currFileEnd = currFileStart + currFileLength;
			//				}
			//			}
			//			catch (Exception e) {
			//
			//			}
			currFileEnd = this.currentAnalysisTime;
		}
		if (currFileEnd == 0) {
			//			System.out.println("OpenNextfile " + currentFile + " " + allFiles.get(currentFile).getName());
			// also check to see if the start time of the next file is the same as the
			// end time of the current file.
			currFileEnd = PamCalendar.getTimeInMillis();
			long lastBit = (long) ((blockSamples * 1000L) / getSampleRate());
			currFileEnd += lastBit;
		}

		if (++currentFileIndex < allFiles.size()) {

			calculateETA();

			long newStartTime = getFileStartTime(getCurrentFile());
			long diff = newStartTime - currFileEnd;
			if (diff > 2000 || diff < -5000 || newStartTime == 0) {
				currentFileIndex--;
				return false;
				/*
				 * Return since it's not possible to merge this file into the
				 * next one. In this instance, DAQ will restart, and the currentfile
				 * counter will increment elsewhere.
				 */
			}
			setFolderProgress();
			//			sayEta();
			/*
			 * I think that here, we just need a check of the file. the prepareInputFile in
			 * this class will (on failure) move straight to the next file and also issue a
			 * stop/start, which is not good if it's trying a continuous file, where this is
			 * being called, if false is returned it should manage moving onto the next file by
			 * itself if we use the super.prep ....
			 */
			ans = super.prepareInputFile();
			if (!ans) {
				//				currentFileIndex--;
				return false;
			}
			currentFileStart = System.currentTimeMillis();
			//			if (ans && audioFormat.getSampleRate() != currentSampleRate && currentFile > 0) {
			//				acquisitionControl.getDaqProcess().setSampleRate(currentSampleRate = audioFormat.getSampleRate(), true);
			//			}
			/**
			 * Send a dataunit to the database to mark the file changeover.
			 */
			DaqStatusDataUnit daqStatusDataUnit = new DaqStatusDataUnit(currentFileStart, currentFileStart, currentFileStart,
					totalSamples, null, "NextFile", "File End",
					acquisitionControl.acquisitionParameters, getSystemName(), totalSamples/getSampleRate(), 0);
			acquisitionControl.getAcquisitionProcess().getDaqStatusDataBlock().addPamData(daqStatusDataUnit);
		}
		return ans;
	}

	@Override
	public void daqHasEnded() {
		currentFileIndex++; // not ideal if paused in a file since it makes starter back up. 
		if (folderInputParameters.repeatLoop && currentFileIndex >= allFiles.size()) {
			resetToStart();
		}
		if (currentFileIndex < allFiles.size()) {
			// only restart if the file ended - not if it stopped
			if (getStreamStatus() == STREAM_ENDED && !PamController.getInstance().isManualStop()) {
				//				System.out.println(String.format("Start new file timer (file %d/%d)",currentFile+1,allFiles.size()));
				newFileTimer.start();
			}
		}
		calculateETA();
		setFolderProgress();

		if (currentFileIndex > 0 && currentFileIndex >= allFiles.size()) {
			fileListComplete();
		}
		//		System.out.println("FolderinputSytem: daqHasEnded");
	}

	private void setFolderProgress() {
		folderProgress.setValue(currentFileIndex);
		folderProgress.setString(String.format("%d/%d", currentFileIndex, folderProgress.getMaximum()));
	}

	protected void calculateETA() {
		long now = System.currentTimeMillis();
		eta = now-currentFileStart;
		eta *= (allFiles.size()-currentFileIndex);
		eta += now;
	}


	JPanel barBit;
	PamProgressBar folderProgress = new PamProgressBar(PamProgressBar.defaultColor);

	private FolderInputPane folderInputPane;

	@Override
	public Component getStatusBarComponent() {

		if (barBit == null) {
			barBit = new PamPanel();
			barBit.setLayout(new BoxLayout(barBit, BoxLayout.X_AXIS));
			barBit.add(new PamLabel("Folder "));
			barBit.add(folderProgress);
			barBit.add(new PamLabel("   "));
			barBit.add(super.getStatusBarComponent());
			folderProgress.setToolTipText("Process through file folder(s)");
		}
		return barBit;
	}

	@Override
	public long getEta() {
		if (currentFileIndex == allFiles.size()-1) {
			return super.getEta();
		}
		return eta;
	}

	@Override
	public Serializable getSettingsReference() {
		return folderInputParameters;
	}

	@Override
	public long getSettingsVersion() {
		return FolderInputParameters.serialVersionUID;
	}

	/**
	 * Check the sample rates of the selected files and, if there is more than one, ask the
	 * user if that's what they want. Called from the Swing dialog when OK is pressed.
	 * @return true to continue, false to return to the dialog.
	 */
	private boolean confirmSampleRates() {
		if (!isSwingSelection()) {
			return true;
		}
		FolderListTracker.Listing listing = listTracker.getCurrent();
		if (listing == null) {
			return true; // nothing has been selected
		}
		if (listTracker.hasFailed(listing)) {
			return PamDialog.showWarning(acquisitionDialog, "Sound files",
					"The selected sound files could not be listed or opened.\n"
					+ "Please select the files or folder again, or make a different selection.");
		}
		if (!listTracker.isReady(listing)) {
			return PamDialog.showWarning(acquisitionDialog, "Sound files",
					"The list of sound files is not complete.\n"
					+ "Please wait for it to finish, or select the files or folder again.");
		}
		List<File> files = SampleRateCheck.distinctFiles(allFiles);
		if (!SampleRateCheck.isWorthScanning(files)) {
			return true;
		}
		return SampleRateCheck.accept(() -> listTracker.isReady(listing),
				() -> new SampleRateScan(files).runScan(),
				result -> acquisitionDialog.showQuestion(acquisitionDialog, "Different sample rates",
						result.getQuestion(mergeFiles.isSelected())));
	}

	/**
	 * Reads sample rates in a background thread while showing a modal progress dialog.
	 */
	private class SampleRateScan implements PamWorkWrapper<SampleRateCheck.Result> {

		private final List<File> files;

		private volatile boolean cancelled = false;

		private SampleRateCheck.Result result;

		private boolean failed = false;

		/**
		 * The file being read. Still set after an error, to tell the user which file it was.
		 */
		private volatile File lastFile;

		/**
		 * Last progress sent to the dialog. Only used in the worker thread.
		 */
		private int lastPercent = -1;

		private SampleRateScan(List<File> files) {
			this.files = files;
		}

		/**
		 * Run the scan. Must be called from the AWT thread, where creating the PamWorker
		 * shows the dialog and doesn't return until the dialog has closed.
		 * @return the result, or null if the scan failed or the user closed the dialog before the end.
		 */
		private SampleRateCheck.Result runScan() {
			new PamWorker<SampleRateCheck.Result>(this, acquisitionDialog, 1, "Checking sample rates");
			cancelled = true; // no effect unless it's still running.
			if (failed) {
				File file = lastFile;
				PamDialog.showWarning(acquisitionDialog, "Sound files", file == null ?
						"The sample rate check stopped because of an error.\n"
						+ "Please check your files, or change your selection." :
						"The sample rate check stopped because of an error at file " + file.getName() + ".\n"
						+ "Please check this file, or change your selection.");
			}
			return result;
		}

		@Override
		public SampleRateCheck.Result runBackgroundTask(PamWorker<SampleRateCheck.Result> pamWorker) {
			return SampleRateCheck.scan(files, this::readSampleRate, () -> cancelled,
					n -> showProgress(pamWorker, n));
		}

		private float readSampleRate(File file) throws Exception {
			lastFile = file;
			float sampleRate;
			try {
				sampleRate = SampleRateCheck.readSampleRate(file);
			}
			catch (Exception e) {
				lastFile = null; // the scan carries on after an exception, but not after an error.
				throw e;
			}
			lastFile = null;
			return sampleRate;
		}

		/**
		 * Only send whole percentages, so that a large folder can't swamp the AWT thread.
		 */
		private void showProgress(PamWorker<SampleRateCheck.Result> pamWorker, int nChecked) {
			int percent = (int) (nChecked * 100L / files.size());
			if (percent != lastPercent) {
				lastPercent = percent;
				pamWorker.update(new PamWorkProgressMessage(percent,
						String.format("Checked %d of %d files", nChecked, files.size())));
			}
		}

		@Override
		public void taskFinished(SampleRateCheck.Result result) {
			this.result = result;
			// the worker gives null after an error, but so does a scan that was cancelled.
			failed = result == null && !cancelled;
		}
	}

	@Override
	public boolean dialogGetParams() {
		// do this first, so that the options below don't change if the user goes back to the dialog.
		if (!confirmSampleRates()) {
			return false;
		}
		folderInputParameters.subFolders = subFolders.isSelected();
		folderInputParameters.mergeFiles = mergeFiles.isSelected();
		folderInputParameters.repeatLoop = repeat.isSelected();
		if (savedSelection == null) {
			resetToStart(); // otherwise wait for dialogClosed
		}
		if (skipSecondsField!=null) {
			try {
				Double skipSeconds = Double.valueOf(skipSecondsField.getText())*1000.; // saved in millis.
				folderInputParameters.skipStartFileTime = skipSeconds.longValue();
			}
			catch (Exception e) {
				return false;
			}
		}

		//get bespoke paramters from selected audio loaders.
		ArrayList<PamAudioFileLoader> loaders = PamAudioFileManager.getInstance().getAudioFileLoaders(allFiles);


		for (PamAudioFileLoader loader : loaders) {
			if (loader.getSettingsPane()!=null) {
				loader.getSettingsPane().getParams();
			}
		}

		return super.dialogGetParams();
	}

	@Override
	public void dialogSetParams() {
		// do a quick check to see if the system type is stored in the parameters.  This field was added
		// to the FileInputParameters class on 23/11/2020, so any psfx created before this time
		// would hold a null.  The system type is used by the getParameterSet method to decide
		// whether or not to include the parameters in the XML output
		if (fileInputParameters.systemType==null) fileInputParameters.systemType=getSystemType();

		super.dialogSetParams();
		subFolders.setSelected(folderInputParameters.subFolders);
		mergeFiles.setSelected(folderInputParameters.mergeFiles);
		repeat.setSelected(folderInputParameters.repeatLoop);
		if (skipSecondsField!=null) {
			skipSecondsField.setText(String.format("%.1f", fileInputParameters.skipStartFileTime/1000.));
		}

	}

	@Override
	public boolean restoreSettings(PamControlledUnitSettings pamControlledUnitSettings) {

		FolderInputParameters newParams;

		try {
			newParams = (FolderInputParameters) pamControlledUnitSettings.getSettings();
		}
		catch (ClassCastException ex) {
			return false;
		}
		setFolderInputParameters(newParams);
		return true;
	}

	public FolderInputParameters getFolderInputParameters() {
		return folderInputParameters;
	}

	public void setFolderInputParameters(FolderInputParameters folderInputParameters) {
		this.folderInputParameters = folderInputParameters;
		fileInputParameters = this.folderInputParameters;
	}

	@Override
	public boolean startSystem(AcquisitionControl daqControl) {
		//System.out.println("FolderInputSystem.startSystem: Start system");
		setFolderProgress();
		return super.startSystem(daqControl);
	}

	//	/**
	//	 * @param audioFileFilter the audioFileFilter to set
	//	 */
	//	public void setAudioFileFilter(PamFileFilter audioFileFilter) {
	//		this.audioFileFilter = audioFileFilter;
	//	}
	//
	//	/**
	//	 * @return the audioFileFilter
	//	 */
	//	public PamFileFilter getAudioFileFilter() {
	//		return audioFileFilter;
	//	}
	@Override
	public String getDeviceName() {
		if (fileInputParameters.recentFiles == null || fileInputParameters.recentFiles.size() < 1) {
			return null;
		}
		return fileInputParameters.recentFiles.get(0);
	}

	public PamFileFilter getAudioFileFilter() {
		return audioFileFilter;
	}

	public void setAudioFileFilter(PamFileFilter audioFileFilter) {
		this.audioFileFilter = audioFileFilter;
	}

	@Override
	public InputStoreInfo getStoreInfo(PamWorkMonitor workMonitor, boolean detail) {

		//		System.out.println("FolderInputSystem: Get store info start:");
		if (allFiles == null || allFiles.size() == 0) {
			// returns null in viewer mode because I stopped it recataloging files 
			// using the online file list. Need to get the offline file mal. 
			return null;
		}
		WavFileType firstFile = allFiles.get(0);
		long firstFileStart = getFileStartTime(firstFile);
		WavFileType lastFile = allFiles.get(allFiles.size()-1);
		long lastFileStart = getFileStartTime(lastFile);
		lastFile.getAudioInfo();
		long lastFileEnd = (long) (lastFileStart + lastFile.getDurationInSeconds()*1000.);
		InputStoreInfo storeInfo = new InputStoreInfo(acquisitionControl, allFiles.size(), firstFileStart, lastFileStart, lastFileEnd);
		if (detail) {
			long[] allFileStarts = new long[allFiles.size()];
			long[] allFileEnds = new long[allFiles.size()];
			for (int i = 0; i < allFiles.size(); i++) {
				WavFileType aFile = allFiles.get(i);
				try {
					//System.out.println("Get file time for " + aFile.getName());
					allFileStarts[i] = getFileStartTime(aFile);
				}
				catch (Exception e) {
					System.err.println("Error getting audio info for " + aFile.getName() + " " + e.getLocalizedMessage());
				}
				aFile.getAudioInfo();
				allFileEnds[i] = (allFileStarts[i] + (long) (aFile.getDurationInSeconds()*1000.));
				if (allFileStarts[i] < firstFileStart) {
					//					System.out.printf("Swap first file from %s to %s\n", firstFile.getName(), allFiles.get(i).getName());
					firstFile = allFiles.get(i);
					firstFileStart = allFileStarts[i];
				}
				if (allFileStarts[i] > lastFileEnd) {
					//					System.out.printf("Swap last file from %s to %s\n", lastFile.getName(), allFiles.get(i).getName());
					lastFile = allFiles.get(i);
					lastFileEnd = allFileStarts[i] + (long) (lastFile.getDurationInSeconds()*1000.);
				}
				if (workMonitor != null) {
					int prog = (i+1)*100/allFiles.size();
					String msg = String.format("File %d of %d: %s", i+1, allFiles.size(), aFile.getName());
					PamWorkProgressMessage progMsg = new PamWorkProgressMessage(prog, msg);
					workMonitor.update(progMsg);
				}
			}
			storeInfo.setFirstFileStart(firstFileStart); // just incase changed.
			storeInfo.setLastFileEnd(lastFileEnd); // just incase changed
			storeInfo.setFileStartTimes(allFileStarts);
			storeInfo.setFileEndTimes(allFileEnds);
		}
		//		System.out.println("FolderInputSystem: Get store info complete:");
		return storeInfo;

	}

	@Override
	public boolean setAnalysisStartTime(long startTime) {

		if (currentAnalysisTime > 0) {
			startTime = currentAnalysisTime;
		}
		/**
		 * Called from the reprocess manager just before PAMGuard starts with a time
		 * we want to process from. This should be equal to the start of one of the files
		 * so all we have to do (in principle) is to set the currentfile to that index and
		 * processing will continue from there.
		 */
		if (allFiles == null || allFiles.size() == 0) {
			System.out.println("Daq setanal start time: no files to check against");
			return false;
		}

//		System.out.printf("setAnalysisStarttTime: checking %d files for start time of %s\n", allFiles.size(), PamCalendar.formatDBDateTime(startTime));
		/*
		 * If the starttime is maxint then there is nothing to do, but we do need to set the file index
		 * correctly to not over confuse the batch processing system.
		 */
		long lastFileTime = getFileStartTime(allFiles.get(allFiles.size()-1));
		if (startTime > lastFileTime) {
			currentFileIndex = allFiles.size();
			System.out.println("Folder Acquisition processing is complete and no files require processing");
			return true;
		}
		for (int i = 0; i < allFiles.size(); i++) {
			long fileStart = getFileStartTime(allFiles.get(i));
			if (fileStart >= startTime) {
				currentFileIndex = i;
				PamCalendar.setSoundFile(true);
				if (startTime > 0) {
					PamCalendar.setSessionStartTime(startTime);
					System.out.printf("Sound Acquisition start processing at file %s time %s\n", allFiles.get(i).getName(),
							PamCalendar.formatDBDateTime(fileStart));
				}
				return true;
			}
		}

		return false;
	}

	/**
	 * Get a status update for batch processing.
	 */
	@Override
	public String getBatchStatus() {
		int nFiles = 0;
		if (allFiles != null) {
			nFiles = allFiles.size();
		}
		int generalStatus = PamController.getInstance().getPamStatus();
		File currFile = getCurrentFile();
		// status string is nFiles, currentFile, generalStatus from PamController and current file as string. 
		String bs = String.format("%d,%d,%d,%s", nFiles,currentFileIndex,generalStatus,currFile);
		return bs;
	}
	
	
	/**
	 * Extra options for the start menu
	 * @param component
	 * @param e
	 */
	public void startButtonXtraActions(Component component, AWTEvent e) {
		if (PamController.getInstance().getRunMode() == PamController.RUN_PAMVIEW) {
			return;
		}
		long currT = currentAnalysisTime;
		if (currT == 0) {
			return;
		}

		JPopupMenu popMenu = new JPopupMenu();
		JMenuItem menuItem = new JMenuItem("Start at first file");
		menuItem.addActionListener(new ActionListener() {
			@Override
			public void actionPerformed(ActionEvent e) {
				startAtStart();
			}
		});
		popMenu.add(menuItem);
		menuItem = new JMenuItem("Continue processing from " + PamCalendar.formatDBDateTime(currT));
		menuItem.addActionListener(new ActionListener() {
			@Override
			public void actionPerformed(ActionEvent e) {
				startAtCurrent(currT);
			}
		});
		popMenu.add(menuItem);
		Point p = new Point(component.getWidth()/2, component.getHeight()/2);

		popMenu.show(component, p.x, p.y);
	}


	private void startAtStart() {
		resetToStart();
		PamController.getInstance().pamStart();
	}


	/**
	 * Reset to start of file list and also the current time to zero. 
	 */
	public void resetToStart() {
		currentFileIndex = 0;
		currentAnalysisTime = 0;
	}

	protected void startAtCurrent(long currT) {
		// can probably control everything from currentAnalysisTime
		PamController.getInstance().pamStart();
	}

	public String getStartButtonToolTip() {
		return "Press to start processing, or right click for more options";
	}
	
	
	/****JavaFX bits***/

	@Override
	public DAQSettingsPane getDAQSpecificPane(AcquisitionPaneFX acquisitionPaneFX) {
		if (folderInputPane==null) this.folderInputPane = new FolderInputPane(this, acquisitionPaneFX);
		return folderInputPane;
	}

	/**
	 * Called by AcquisitionDialog.SetParams so that the dialog node can update it's
	 * fields.
	 */
	public void dialogFXSetParams() {
		folderInputPane.setParams(folderInputParameters);
	}

}
