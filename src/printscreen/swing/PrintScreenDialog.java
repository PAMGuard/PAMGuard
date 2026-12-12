package printscreen.swing;

import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

import javax.imageio.ImageIO;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.border.TitledBorder;

import PamController.PamControlledUnit;
import PamController.PamController;
import PamUtils.SelectFolder;
import PamView.ClipboardCopier;
import PamView.PamTabPanel;
import PamView.component.PamSettingsIconButton;
import PamView.dialog.PamDialog;
import PamView.dialog.PamGridBagContraints;
import PamView.dialog.SourcePanel;
import PamView.panel.PamAlignmentPanel;
import PamguardMVC.PamDataBlock;
import PamguardMVC.PamDataUnit;
import PamguardMVC.dataSelector.DataSelector;
import annotation.handler.AnnotationChoiceHandler;
import annotation.handler.AnnotationsSelectionPanel;
import printscreen.PrintScreenControl;
import printscreen.PrintScreenParameters;

public class PrintScreenDialog extends PamDialog {

	private static final long serialVersionUID = 1L;

	private SelectFolder folderSelector;
	
	private JComboBox<String> typesList;
	
	private JRadioButton fullFrames, specifyTab;
	
	private JComboBox<String> tabNames;

	private PrintScreenParameters params;

	private PrintScreenControl printScreenControl;
	
	private static PrintScreenDialog singleInstance;
	
	private AnnotationsSelectionPanel annotationsSelectionPanel;
	
	private JCheckBox enableTriggers;
	
	private SourcePanel triggerSource;
	
	private PamSettingsIconButton triggerFilter;
	
	private PrintScreenDialog(PrintScreenControl printScreenControl, Window parentFrame) {
		super(parentFrame, "Print Screen Options", true);
		this.printScreenControl = printScreenControl;
		
		fullFrames = new JRadioButton("All frames");
		specifyTab = new JRadioButton("Specific tab");
		ButtonGroup bg = new ButtonGroup();
		bg.add(specifyTab);
		bg.add(fullFrames);
		TabSelection tabSel = new TabSelection();
		specifyTab.addActionListener(tabSel);
		fullFrames.addActionListener(tabSel);
		tabNames = new JComboBox<String>();
		//find the tabs that can be printed. 
		PamController pamCtrl = PamController.getInstance();
		int nUnit = pamCtrl.getNumControlledUnits();
		for (int i = 0; i < nUnit; i++) {
			PamControlledUnit aUnit = pamCtrl.getControlledUnit(i);
			PamTabPanel tabPanel = aUnit.getTabPanel();
			if (tabPanel == null) {
				continue;
			}
			ClipboardCopier copier = aUnit.getTabClipCopier();
			if (copier == null) {
				continue;
			}
			tabNames.addItem(aUnit.getUnitName());
		}
		
		JPanel mainPanel = new JPanel();
		mainPanel.setLayout(new BoxLayout(mainPanel, BoxLayout.Y_AXIS));
//		GridBagConstraints c = new PamGridBagContraints();
		folderSelector = new SelectFolder("Output Folder", 30, true);
		folderSelector.setSubFolderButtonName("Store in sub folders by date");
		JComponent panel;
		mainPanel.add(panel = folderSelector.getFolderPanel());
		panel.setBorder(new TitledBorder("Output Folder"));
		
		JPanel formatPanel = new JPanel(new GridBagLayout());
		GridBagConstraints c = new PamGridBagContraints();
		formatPanel.setBorder(new TitledBorder("Print selection"));
		typesList = new JComboBox<>();
		String[] types = ImageIO.getWriterFileSuffixes();
		for (int i = 0; i < types.length; i++) {
			typesList.addItem(types[i]);
		}
		formatPanel.add(fullFrames, c);
		c.gridx++;
		formatPanel.add(specifyTab, c);
		c.gridy++;
		c.gridx = 0;
		formatPanel.add(new JLabel("Tab name ", JLabel.RIGHT), c);
		c.gridx++;
		formatPanel.add(tabNames, c);
		c.gridx = 0;
		c.gridy++;
		formatPanel.add(new JLabel("Output format ", JLabel.RIGHT), c);
		c.gridx++;
		formatPanel.add(typesList, c);
		mainPanel.add(new PamAlignmentPanel(formatPanel, BorderLayout.WEST, true));
		
		enableTriggers = new JCheckBox("Triggered image saving");
		triggerSource = new SourcePanel(this, PamDataUnit.class, false, true);
		triggerFilter = new PamSettingsIconButton();
		enableTriggers.addActionListener(tabSel);
		triggerSource.addSelectionListener(new ActionListener() {
			@Override
			public void actionPerformed(ActionEvent e) {
				triggerSelection();
			}
		});
		triggerFilter.addActionListener(new ActionListener() {
			@Override
			public void actionPerformed(ActionEvent e) {
				triggerFilterAction();
			}
		});
		JPanel triggerPanel = new JPanel(new GridBagLayout());
		c.gridx = c.gridy = 0;
		triggerPanel.setBorder(new TitledBorder("Trigger"));
		triggerPanel.add(enableTriggers, c);
		c.gridy++;
		triggerPanel.add(triggerSource.getPanel(), c);
		c.gridx++;
		triggerPanel.add(triggerFilter, c);
		mainPanel.add(new PamAlignmentPanel(triggerPanel, BorderLayout.WEST, true));
		
		JPanel annotationPanel = new JPanel(new BorderLayout());
		AnnotationChoiceHandler annotationHandler = printScreenControl.getAnnotationHandler();
		annotationsSelectionPanel = new AnnotationsSelectionPanel(annotationHandler);
		annotationPanel.add(BorderLayout.WEST, annotationsSelectionPanel.getDialogComponent());
		annotationPanel.setBorder(new TitledBorder("Annotations"));
		mainPanel.add(annotationPanel);
		
		setDialogComponent(mainPanel);
	}
	
	protected void triggerFilterAction() {
		PamDataBlock selTrig = triggerSource.getSource();
		if (selTrig == null) {
			return;
		}
		DataSelector filt = selTrig.getDataSelector(printScreenControl.getTriggerFilterName(), false);
		if (filt == null) {
			return;
		}
		filt.showSelectDialog(this);
	}

	protected void triggerSelection() {
		enableControls();
	}

	public static PrintScreenParameters showDialog(PrintScreenControl printScreenControl, Window parentFrame, PrintScreenParameters params) {
//		if (singleInstance == null || singleInstance.getOwner() != parentFrame) {
			singleInstance = new PrintScreenDialog(printScreenControl, parentFrame);
//		}
		singleInstance.setParams(params);
		singleInstance.setVisible(true);
		return singleInstance.params;
	}

	private void setParams(PrintScreenParameters params) {
		this.params = params;
		folderSelector.setFolderName(params.getDestFolder());
		folderSelector.setIncludeSubFolders(params.datedSubFolders);
		typesList.setSelectedItem(params.imageType);
		annotationsSelectionPanel.setParams();
		specifyTab.setSelected(params.specifyTab);
		fullFrames.setSelected(!params.specifyTab);
		if (params.tabName != null) {
			tabNames.setSelectedItem(params.tabName);
		}
		enableTriggers.setSelected(params.autoTrigger);
		triggerSource.setSource(params.triggerDataName);
		
		enableControls();
	}
	
	private class TabSelection implements ActionListener {

		@Override
		public void actionPerformed(ActionEvent e) {
			enableControls();
		}
		
	}
	
	private void enableControls() {
		int nN = tabNames.getItemCount();
		boolean enNames = specifyTab.isSelected() && nN > 0;
		tabNames.setEnabled(enNames);
		
		// work out what to enable in the trigger panel.
		boolean en = enableTriggers.isSelected();
		triggerSource.setEnabled(en);
		if (en == false) {
			triggerFilter.setEnabled(false);
		}
		else {
			boolean enFilt = false;
			PamDataBlock selBlock = triggerSource.getSource();
			if (selBlock != null) {
				enFilt = selBlock.getDataSelector(printScreenControl.getTriggerFilterName(), false) != null;
			}
			triggerFilter.setEnabled(enFilt);
		}
	}

	@Override
	public boolean getParams() {
		params.setDestFolder(folderSelector.getFolderName(true));
		params.datedSubFolders = folderSelector.isIncludeSubFolders();
		params.imageType = typesList.getSelectedItem().toString();
		params.specifyTab = specifyTab.isSelected();
		params.tabName = (String) tabNames.getSelectedItem();
		if (params.specifyTab && params.tabName == null) {
			return showWarning("You must select full frames or specify which tab you want saved");
		}
		params.autoTrigger = enableTriggers.isSelected();
		params.triggerDataName = triggerSource.getSourceName();
		if (params.autoTrigger && params.triggerDataName == null) {
			return showWarning("You must select a datablock for automatic triggering");
		}
		return annotationsSelectionPanel.getParams();
		
	}

	@Override
	public void cancelButtonPressed() {
		params = null;
	}

	@Override
	public void restoreDefaultSettings() {
		setParams(new PrintScreenParameters());
	}

}
