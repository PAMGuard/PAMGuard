package printscreen;

import java.awt.Frame;
import java.awt.Graphics2D;
import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.Serializable;

import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.JMenuItem;
import javax.swing.Timer;

import PamController.PamControlledUnit;
import PamController.PamControlledUnitSettings;
import PamController.PamController;
import PamController.PamControllerInterface;
import PamController.PamGUIManager;
import PamController.PamSettingManager;
import PamController.PamSettings;
import PamUtils.FileFunctions;
import PamUtils.PamCalendar;
import PamView.ClipboardCopier;
import PamView.GuiFrameManager;
import PamView.PamSidePanel;
import PamguardMVC.PamDataBlock;
import PamguardMVC.PamDataUnit;
import PamguardMVC.PamObservable;
import PamguardMVC.PamProcess;
import PamguardMVC.dataSelector.DataSelector;
import annotation.handler.AnnotationChoiceHandler;
import annotation.string.StringAnnotationType;
import annotation.userforms.UserFormAnnotationType;
import generalDatabase.DBControlUnit;
import printscreen.swing.PrintScreenDialog;
import printscreen.swing.PrintSidePanel;

public class PrintScreenControl extends PamControlledUnit implements PamSettings {

	public static String unitType = "Print Screen";
	
	private PrintScreenParameters printScreenParameters = new PrintScreenParameters();
	
	private PrintScreenProcess printScreenProcess;
	
	private PrintScreenDataBlock printScreenDataBlock;

	private AnnotationChoiceHandler annotationHandler;

	private PrintScreenLogging screenLogging;
	
	public PrintScreenControl(String unitName) {
		super(unitType, unitName);
		printScreenProcess = new PrintScreenProcess(this);
		printScreenDataBlock = new PrintScreenDataBlock("Screen Captures", printScreenProcess);
		printScreenDataBlock.SetLogging(screenLogging = new PrintScreenLogging(this));
		printScreenProcess.addOutputDataBlock(printScreenDataBlock);
		addPamProcess(printScreenProcess);
		
		// now add optional annotations ...
		annotationHandler = new PrintScreenAnnotationChoiceHandler(this, printScreenDataBlock);
		printScreenDataBlock.setAnnotationHandler(annotationHandler);
		printScreenDataBlock.addDataAnnotationType(new StringAnnotationType("Comment", 50));
		printScreenDataBlock.addDataAnnotationType(new UserFormAnnotationType(printScreenDataBlock));
		
		PamSettingManager.getInstance().registerSettings(this);
	}

	@Override
	public Serializable getSettingsReference() {
		return printScreenParameters;
	}

	@Override
	public long getSettingsVersion() {
		return PrintScreenParameters.serialVersionUID;
	}

	@Override
	public boolean restoreSettings(PamControlledUnitSettings pamControlledUnitSettings) {
		printScreenParameters = ((PrintScreenParameters) pamControlledUnitSettings.getSettings()).clone();
		return (printScreenParameters != null);
	}
	
	@Override
	public void notifyModelChanged(int changeType) {
		super.notifyModelChanged(changeType);
		switch (changeType) {
		case PamControllerInterface.INITIALIZATION_COMPLETE:
			annotationHandler.loadAnnotationChoices();
			printScreenProcess.prepareProcess();
			sortSQLLogging();
			break;
		}
	}
	/**
	 * Check all the SQL Logging additions are set up correctly. 
	 */
	protected void sortSQLLogging() {
		screenLogging.setTableDefinition(screenLogging.createBaseTable());
		if (annotationHandler.addAnnotationSqlAddons(screenLogging) > 0) {
			// will have to recheck the table in the database. 
			DBControlUnit dbc = DBControlUnit.findDatabaseControl();
			if (dbc != null) {
				dbc.getDbProcess().checkTable(screenLogging.getTableDefinition());
			}
		}
	}

	/**
	 * Print selection of frames or tabs to files. . 
	 */
	public void printScreen() {
		if (printScreenParameters.specifyTab) {
			printTab(printScreenParameters.tabName);
		}
		else {
			printFrames();
		}
	}
	private void printFrames() {
		long timeMillis = PamCalendar.getTimeInMillis();
		GuiFrameManager frameManager = PamController.getInstance().getGuiFrameManager();
		int nFrames = frameManager.getNumFrames();
		for (int i = 0; i < nFrames; i++) {
			JFrame aFrame = frameManager.getFrame(i);
			printFrame(i, aFrame, timeMillis);
		}
	}
	
	/**
	 * Print the tab with specified name
	 * @param tabName
	 * @return
	 */
	private boolean printTab(String tabName) {
		long timeMillis = PamCalendar.getTimeInMillis();
		// Find the correct unit tab to print
		ClipboardCopier clipboardCopier = findClipboardCopier(tabName);
		if (clipboardCopier == null) {
			return false;
		}
		BufferedImage image = clipboardCopier.createTransferImage();
		if (image == null) {
			return false;
		}
		File fileName = getImageFileName(tabName, timeMillis);

        PrintScreenDataUnit psdu = new PrintScreenDataUnit(timeMillis, -1, fileName.getName(), image);     
        // do the annotation now, so that if an annotation returns false, nothing is saved. 
        boolean ok = annotationHandler.annotateDataUnit(getGuiFrame(), psdu);
    	if (!ok) {
    		return false;
    	}
    	
        try {
			ImageIO.write(image, printScreenParameters.imageType, fileName);
//			System.out.println("Write image to " + fileName);
		} catch (IOException e) {
//			System.err.println("Unable to write screen file " + fileName + " Error " + e.getMessage());
			return false;
		}
        printScreenDataBlock.addPamData(psdu);
        return true;
	}
	
	private ClipboardCopier findClipboardCopier(String tabName) {
		// Find the correct unit tab to print
		if (tabName == null) {
			return null;
		}
		PamController pamCtrl = PamController.getInstance();
		int nUnits = pamCtrl.getNumControlledUnits();
		for (int i = 0; i < nUnits; i++) {
			PamControlledUnit aUnit = pamCtrl.getControlledUnit(i);
			if (aUnit.getUnitName().equals(tabName) == false) {
				continue;
			}
			ClipboardCopier clipCopier = aUnit.getTabClipCopier();
			if (clipCopier != null) {
				return clipCopier;
			}
		}
		return null;
	}
	
	private File getImageFileName(String filePrefix, long timeMillis) {

        File outFolder = FileFunctions.getStorageFileFolder(printScreenParameters.getDestFolder(), timeMillis, printScreenParameters.datedSubFolders, true);
        String fileName = PamCalendar.createFileName(timeMillis, outFolder.getAbsolutePath(), filePrefix, printScreenParameters.imageType);
        File imageFile = new File(fileName); 
        return imageFile;
	}

	private boolean printFrame(int frameIndex, JFrame aFrame, long timeMillis) {
		/*
		 * 
            BufferedImage image = new BufferedImage(getWidth(), getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics2D = image.createGraphics();
            frame.paint(graphics2D);
            ImageIO.write(image,"jpeg", new File("/home/deniz/Desktop/jmemPractice.jpeg"));
       
		 */
        BufferedImage image = new BufferedImage(aFrame.getWidth(), aFrame.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics2D = image.createGraphics();
        aFrame.paint(graphics2D);
        String filePrefix = String.format("PAMFrame_%d_", frameIndex);
       File imageFile = getImageFileName(filePrefix, timeMillis); 


       PrintScreenDataUnit psdu = new PrintScreenDataUnit(timeMillis, frameIndex, imageFile.getName(), image);

       // do the annotation now, so that if an annotation returns false, nothing is saved. 
        if (frameIndex == 0) {
        	// only do annotations for the first frame to keep life simple. 
        	boolean ok = annotationHandler.annotateDataUnit(getGuiFrame(), psdu);
        	if (!ok) {
        		return false;
        	}
        }
        
        try {
			ImageIO.write(image, printScreenParameters.imageType, imageFile);
//			System.out.println("Write image to " + imageFile);
		} catch (IOException e) {
//			System.err.println("Unable to write screen file " + fileName + " Error " + e.getMessage());
			return false;
		}
        printScreenDataBlock.addPamData(psdu);
        return true;
	}

	/* (non-Javadoc)
	 * @see PamController.PamControlledUnit#getSidePanel()
	 */
	@Override
	public PamSidePanel getSidePanel() {
		PrintSidePanel sidePanel = new PrintSidePanel(this);
		return sidePanel;
	}

	public static String getToolTip() {
		return "Capture PAMGuard screens to time-stamped image files and the clipboard.  Use <CTRL-P> as a shortcut"; 
	}

	/* (non-Javadoc)
	 * @see PamController.PamControlledUnit#createDetectionMenu(java.awt.Frame)
	 */
	@Override
	public JMenuItem createDetectionMenu(Frame parentFrame) {
		JMenuItem menuItem = new JMenuItem(getUnitName() + " options...");
		menuItem.addActionListener(new ActionListener() {
			@Override
			public void actionPerformed(ActionEvent e) {
				showOptionsMenu(parentFrame);
			}
		});
		return menuItem;
	}

	protected void showOptionsMenu(Frame parentFrame) {
		PrintScreenParameters newParams = PrintScreenDialog.showDialog(this, parentFrame, printScreenParameters.clone());
		if (newParams != null) {
			printScreenParameters = newParams;
			sortSQLLogging();
			printScreenProcess.prepareProcess();
		}
	}
	
	private class PrintScreenProcess extends PamProcess {

		private PamDataBlock triggerDataBlock;

		public PrintScreenProcess(PamControlledUnit pamControlledUnit) {
			super(pamControlledUnit, null);
			// TODO Auto-generated constructor stub
		}

		@Override
		public void pamStart() {
			// TODO Auto-generated method stub
			
		}

		@Override
		public void pamStop() {
			// TODO Auto-generated method stub
			
		}

		@Override
		public void prepareProcess() {
			// sort out subscription to triggered data. 
			if (printScreenParameters.autoTrigger == false) {
				setParentDataBlock(null);
				return;
			}
			else {
				triggerDataBlock = PamController.getInstance().getDataBlockByLongName(printScreenParameters.triggerDataName);
				setParentDataBlock(triggerDataBlock); // if it's null, it's null. No drama. 
			}
		}

		@Override
		public void newData(PamObservable o, PamDataUnit arg) {
			maybeTrigger(arg);
		}

		@Override
		public void updateData(PamObservable o, PamDataUnit arg) {
			// for now, don't do updates, just new data.
//			maybeTrigger(arg);
		}
		
		private void maybeTrigger(PamDataUnit arg) {
			DataSelector selector = triggerDataBlock.getDataSelector(getTriggerFilterName(), false);
			if (selector != null && selector.scoreData(arg) <= 0) {
				return;
			}
			// have passed selection, so fire the save ...
			if (printScreenParameters.triggerDelay > 0) {
				Timer t = new Timer(printScreenParameters.triggerDelay * 1000, new ActionListener() {
					@Override
					public void actionPerformed(ActionEvent e) {
						printScreen();
					}
				});
				t.setRepeats(false);
				t.start();
			}
			else {
				printScreen();
			}
		}
	}

	/**
	 * @return the printScreenParameters
	 */
	public PrintScreenParameters getPrintScreenParameters() {
		return printScreenParameters;
	}
	
	/**
	 * Get a name to use with data trigger filters. 
	 * @return
	 */
	public String getTriggerFilterName() {
		return printScreenDataBlock.getLongDataName();
	}

	/**
	 * @return the printScreenProcess
	 */
	public PrintScreenProcess getPrintScreenProcess() {
		return printScreenProcess;
	}

	/**
	 * @return the printScreenDataBlock
	 */
	public PrintScreenDataBlock getPrintScreenDataBlock() {
		return printScreenDataBlock;
	}

	/**
	 * @return the annotationHandler
	 */
	public AnnotationChoiceHandler getAnnotationHandler() {
		return annotationHandler;
	}

}
