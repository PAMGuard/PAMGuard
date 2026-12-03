package whistlesAndMoans;

import java.awt.BorderLayout;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.math.BigDecimal;
import java.math.MathContext;

import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.border.TitledBorder;

import PamController.PamController;
import PamView.GeneralProjector.ParameterUnits;
import PamView.dialog.GroupedSourcePanel;
import PamView.dialog.PamDialog;
import PamView.dialog.PamGridBagContraints;
import PamguardMVC.DataBlock2D;
import PamguardMVC.PamDataBlock;
import PamguardMVC.PamProcess;
import cepstrum.CepstrumProcess;
import dataPlotsFX.data.DataTypeInfo;
import PamView.dialog.warn.WarnOnce;
import deepWhistle.MaskedFFTProcess;
import fftManager.FFTDataUnit;
import spectrogramNoiseReduction.SpectrogramNoiseDialogPanel;
import spectrogramNoiseReduction.SpectrogramNoiseSettings;

public class WhistleToneDialog extends PamDialog {

	private static WhistleToneDialog singleInstance;
	
	private WhistleMoanControl whistleMoanControl;
	
	private WhistleToneParameters whistleToneParameters;
	
	private GroupedSourcePanel sourcePanel;
	
	private JTextField minFreq, maxFreq;
	
	/**
	 * Unit labels for the min and max search values. These are Hz for a normal
	 * spectrogram but seconds (quefrency) for a cepstrum source.
	 */
	private JLabel minFreqUnits, maxFreqUnits;
	
	/**
	 * Labels for the min and max search values. Frequency for a spectrogram, quefrency
	 * for a cepstrum shown in seconds. 
	 */
	private JLabel minFreqLabel, maxFreqLabel;
	
	/**
	 * Unit selectors for a cepstrum source, which can be entered either as quefrency in
	 * seconds or as frequency in Hz (1/quefrency). Shown in place of the unit labels. 
	 */
	private JComboBox<String> minUnitsBox, maxUnitsBox;
	
	private static final int UNITS_SECONDS = 0;
	private static final int UNITS_HZ = 1;
	
	/**
	 * The current source is a cepstrum (data in seconds). 
	 */
	private boolean cepstrumSource;
	
	/**
	 * The min and max values of a cepstrum source are currently displayed in Hz. 
	 */
	private boolean showingHz;
	
	/**
	 * Stop the unit selectors responding while they are set programmatically. 
	 */
	private boolean settingUnits;
	
	private JComboBox connectType;
	
	private JTextField minLength, minPixels, maxCrossLength;
	
	private JComboBox fragmentation;
	
	private JCheckBox removeStubs;
	
	private SpectrogramNoiseDialogPanel spectrogramNoiseDialogPanel;
	
	private WhistleToneDialog(Window parentFrame, WhistleMoanControl whistleMoanControl) {
		super(parentFrame, "Whistle and Moan Detector", true);
		this.whistleMoanControl = whistleMoanControl;

		JPanel p = new JPanel(new BorderLayout());
		sourcePanel = new GroupedSourcePanel(this, "Source of FFT data", FFTDataUnit.class, true, true, true);
		p.add(BorderLayout.NORTH, sourcePanel.getPanel());
		sourcePanel.addSelectionListener(new ActionListener() {
			@Override
			public void actionPerformed(ActionEvent e) {
				sourceSelection();
			}
		});
		
		JPanel d = new JPanel();
		d.setBorder(new TitledBorder("Connections"));
		d.setLayout(new GridBagLayout());
		GridBagConstraints c = new PamGridBagContraints();
		minUnitsBox = new JComboBox<String>(new String[] {"s", "Hz"});
		maxUnitsBox = new JComboBox<String>(new String[] {"s", "Hz"});
		minUnitsBox.addActionListener(new UnitsListener(minUnitsBox));
		maxUnitsBox.addActionListener(new UnitsListener(maxUnitsBox));
		String unitsTip = "Enter the cepstrum search range as quefrency in seconds or as frequency in Hz (1/seconds)";
		minUnitsBox.setToolTipText(unitsTip);
		maxUnitsBox.setToolTipText(unitsTip);
		minUnitsBox.setVisible(false);
		maxUnitsBox.setVisible(false);
		// the unit label and the unit selector share a cell. Only one is visible at a time
		addComponent(d, minFreqLabel = new JLabel("Min Frequency "), c);
		c.gridx++;
		addComponent(d, minFreq = new JTextField(5), c);
		c.gridx++;
		addComponent(d, minFreqUnits = new JLabel(" Hz"), c);
		addComponent(d, minUnitsBox, c);
		c.gridy++;
		c.gridx = 0;
		addComponent(d, maxFreqLabel = new JLabel("Max Frequency "), c);
		c.gridx++;
		addComponent(d, maxFreq = new JTextField(5), c);
		c.gridx++;
		addComponent(d, maxFreqUnits = new JLabel(" Hz"), c);
		addComponent(d, maxUnitsBox, c);
		c.gridy++;
		c.gridx = 0;
		addComponent(d, new JLabel("Connection Type "), c);
		c.gridx++;
		c.gridwidth = 2;
		addComponent(d, connectType = new JComboBox(), c);
		connectType.addItem("Connect 4 (sides only)");
		connectType.addItem("Connect 8 (sides and diagonals)");
		c.gridy++;
		c.gridx=0;
		c.gridwidth = 1;
		
		JPanel e = d;//new JPanel();
//		e.setLayout(new GridBagLayout());
//		c = new PamGridBagContraints();
//		e.setBorder(new TitledBorder("Selection"));
		addComponent(e, new JLabel("Minimum length "), c);
		c.gridx++;
		addComponent(e, minLength = new JTextField(5), c);
		c.gridx++;
		addComponent(e, new JLabel(" time slices"), c);
		c.gridy++;
		c.gridx = 0;
		addComponent(e, new JLabel("Minimum total size "), c);
		c.gridx++;
		addComponent(e, minPixels = new JTextField(5), c);
		c.gridx++;
		addComponent(e, new JLabel(" pixels"), c);
		c.gridy++;
		c.gridx=0;
		addComponent(e, new JLabel(" Shape 'stubs' ", SwingConstants.RIGHT), c);
		c.gridx++;
		addComponent(e, removeStubs = new JCheckBox("Remove small stubs"), c);
		c.gridy++;
		c.gridx=0;
		addComponent(e, new JLabel("Crossing and Joining "), c);
		c.gridx++;
		c.gridwidth = 2;
		addComponent(e, fragmentation = new JComboBox(), c);
		c.gridy++;
		c.gridx = 0;
		c.gridwidth = 1;
		addComponent(e, new JLabel("Max Cross length "), c);
		c.gridx++;
		addComponent(e, maxCrossLength = new JTextField(5), c);
		c.gridx++;
		addComponent(e, new JLabel(" time slices"), c);
		fragmentation.addItem("Leave branched regions intact");
		fragmentation.addItem("Discard branched regions");
		fragmentation.addItem("Separate all branches");
		fragmentation.addItem("Re-link across joins");
		fragmentation.addActionListener(new FragmentationListener());

		p.add(BorderLayout.CENTER, d);
//		p.add(BorderLayout.SOUTH, e);	
		
		connectType.setToolTipText("Search type (sides, or sides and diagonals");
		minLength.setToolTipText("Minimum length of sound, (FFT time bins)");
		minPixels.setToolTipText("Minimum total area of sound (FFT time-frequency bins)");
		fragmentation.setToolTipText("Handling of crossing, merging and branching sounds");
		maxCrossLength.setToolTipText("Maximum duration of a crossing region when whistles cross (FFT time bins)");
		removeStubs.setToolTipText("Remove short bits of whistle shape stickint out from main contour: helps reduce whistle fragmentation");
		
		
		JTabbedPane tabbedPane = new JTabbedPane();
		tabbedPane.add("Detection", p);
		
		spectrogramNoiseDialogPanel = new SpectrogramNoiseDialogPanel(whistleMoanControl.getSpectrogramNoiseProcess());
		spectrogramNoiseDialogPanel.setSourcePanel(sourcePanel);
		tabbedPane.add("Noise and Thresholding", spectrogramNoiseDialogPanel.getPanel());
		sourcePanel.excludeDataBlock(whistleMoanControl.getSpectrogramNoiseProcess().getOutputDataBlock(), true);
//		sourcePanel.excludeDataBlock(whistleToneControl.getWhistleToneProcess()., exclude)
		
		setHelpPoint("detectors.whistleMoanHelp.docs.whistleMoan_Overview");
		
		setDialogComponent(tabbedPane);
	}
	
	public static WhistleToneParameters showDialog(Frame parentFrame, WhistleMoanControl whitesWhistleControl) {
		if (singleInstance == null || whitesWhistleControl != singleInstance.whistleMoanControl ||
				parentFrame != singleInstance.getOwner()) {
			singleInstance = new WhistleToneDialog(parentFrame, whitesWhistleControl);
		}
		singleInstance.whistleToneParameters = whitesWhistleControl.whistleToneParameters;
		singleInstance.setParams();
		singleInstance.setVisible(true);
		
		return singleInstance.whistleToneParameters;
	}

	@Override
	public void cancelButtonPressed() {
		whistleToneParameters = null;
	}

	protected void sourceSelection() {
		checkFrequencyRange();
	}

	private void setParams() {
//		sourcePanel.setSource(whistleToneParameters.dataSource);
//		sourcePanel.setChannelList(whistleToneParameters.channelList);
		sourcePanel.setParams(whistleToneParameters);
		showingHz = whistleToneParameters.cepstrumRangeInHz;
		double minV = whistleToneParameters.getMinFrequency();
		double maxV = whistleToneParameters.
				getMaxFrequency(whistleMoanControl.getWhistleToneProcess().getSampleRate());
		if (whistleToneParameters.getConnectType() == 8) {
			connectType.setSelectedIndex(1);
		}
		else {
			connectType.setSelectedIndex(0);
		}
		minLength.setText(String.format("%d", whistleToneParameters.minLength));
		minPixels.setText(String.format("%d", whistleToneParameters.minPixels));
		fragmentation.setSelectedIndex(whistleToneParameters.fragmentationMethod);
		maxCrossLength.setText(String.format("%d", whistleToneParameters.maxCrossLength));
		removeStubs.setSelected(!whistleToneParameters.keepShapeStubs);
		spectrogramNoiseDialogPanel.setParams(whistleToneParameters.getSpecNoiseSettings());
		
		checkFrequencyRange(minV, maxV);
		enableControls();
	}
	
	/**
	 * Check frequency range and insert sensible values if the current ones
	 * are outside the range. 
	 */
	private void checkFrequencyRange() {
		double[] range = readRange();
		checkFrequencyRange(range[0], range[1]);
	}
	
	/**
	 * Set up the unit labels and selectors for the current source, check the 
	 * frequency range, insert sensible values if the given ones are outside the 
	 * range and display them. 
	 * @param minV min search value in source data units (NaN if not known)
	 * @param maxV max search value in source data units (NaN if not known)
	 */
	private void checkFrequencyRange(double minV, double maxV) {
		PamDataBlock dataBlock = sourcePanel.getSource();
		if (dataBlock instanceof DataBlock2D == false) {
			cepstrumSource = false;
			updateUnitControls(" Hz");
			writeRange(minV, maxV);
			return;
		}
		DataBlock2D db2d = (DataBlock2D) dataBlock;
		double minF = db2d.getMinDataValue();
		double maxF = db2d.getMaxDataValue();
		/*
		 * The range is in the units of the source data, which is Hz for a 
		 * spectrogram but seconds for a cepstrum, so label it accordingly. 
		 */
		String units = " Hz";
		DataTypeInfo scaleInfo = db2d.getScaleInfo();
		if (scaleInfo != null && scaleInfo.dataUnits != null) {
			units = " " + scaleInfo.dataUnits.toString();
		}
		cepstrumSource = scaleInfo != null && scaleInfo.dataUnits == ParameterUnits.SECONDS;
		updateUnitControls(units);
		if (Double.isNaN(maxV) || maxV > maxF || maxV <= 0) {
			maxV = maxF;
		}
		/*
		 * Also reset the minimum if it's out of range, e.g. a value in Hz left over from 
		 * a spectrogram source when the source is now a cepstrum in seconds. Otherwise 
		 * min and max both clamp to the top bin and nothing is ever detected. 
		 */
		if (Double.isNaN(minV) || minV < minF || minV >= maxV) {
			minV = minF;
		}
		writeRange(minV, maxV);
	}
	
	/**
	 * Show either the fixed unit labels, or for a cepstrum source, the seconds / Hz 
	 * selectors, and set the row labels to match. 
	 * @param units units of the source data. 
	 */
	private void updateUnitControls(String units) {
		boolean changed = minUnitsBox.isVisible() != cepstrumSource;
		minFreqUnits.setText(units);
		maxFreqUnits.setText(units);
		minFreqUnits.setVisible(!cepstrumSource);
		maxFreqUnits.setVisible(!cepstrumSource);
		minUnitsBox.setVisible(cepstrumSource);
		maxUnitsBox.setVisible(cepstrumSource);
		settingUnits = true;
		minUnitsBox.setSelectedIndex(showingHz ? UNITS_HZ : UNITS_SECONDS);
		maxUnitsBox.setSelectedIndex(showingHz ? UNITS_HZ : UNITS_SECONDS);
		settingUnits = false;
		String name = isDisplayHz() || !cepstrumSource ? "Frequency" : "Quefrency";
		minFreqLabel.setText("Min " + name + " ");
		maxFreqLabel.setText("Max " + name + " ");
		minFreq.setToolTipText("Minimum search " + name.toLowerCase());
		maxFreq.setToolTipText("Maximum search " + name.toLowerCase());
		if (changed) {
			pack();
		}
	}
	
	/**
	 * @return true if the source is a cepstrum and its range is currently displayed in Hz. 
	 */
	private boolean isDisplayHz() {
		return cepstrumSource && showingHz;
	}
	
	/**
	 * Sample rate of the current source, used to convert a quefrency of 0 to Hz. 
	 * @return sample rate in Hz
	 */
	private double getSourceSampleRate() {
		PamDataBlock dataBlock = sourcePanel.getSource();
		if (dataBlock != null && dataBlock.getSampleRate() > 0) {
			return dataBlock.getSampleRate();
		}
		return whistleMoanControl.getWhistleToneProcess().getSampleRate();
	}
	
	/**
	 * Maximum value of the current source data, used to convert 0 Hz to a quefrency. 
	 * @return max data value, or infinity if unknown. 
	 */
	private double getSourceMaxValue() {
		PamDataBlock dataBlock = sourcePanel.getSource();
		if (dataBlock instanceof DataBlock2D) {
			return ((DataBlock2D) dataBlock).getMaxDataValue();
		}
		return Double.POSITIVE_INFINITY;
	}
	
	/**
	 * Display a min and max search range. Values are in source data units. For a 
	 * cepstrum shown in Hz they are converted to 1/seconds, which reverses the order, so
	 * the min field gets 1/max quefrency and the max field gets 1/min quefrency. A 
	 * quefrency of 0 is shown as the sample rate (the frequency of a single sample period). 
	 * @param minV min value in source units (NaN for blank)
	 * @param maxV max value in source units (NaN for blank)
	 */
	private void writeRange(double minV, double maxV) {
		if (isDisplayHz()) {
			double sampleRate = getSourceSampleRate();
			double minHz = maxV > 0 ? 1. / maxV : 0;
			double maxHz = minV > 0 ? Math.min(1. / minV, sampleRate) : sampleRate;
			if (Double.isNaN(maxV)) minHz = Double.NaN;
			if (Double.isNaN(minV)) maxHz = Double.NaN;
			minV = minHz;
			maxV = maxHz;
		}
		minFreq.setText(Double.isNaN(minV) ? "" : formatRangeValue(minV));
		maxFreq.setText(Double.isNaN(maxV) ? "" : formatRangeValue(maxV));
	}
	
	/**
	 * Read the min and max search range from the dialog, converting from Hz back 
	 * to seconds if a cepstrum range is displayed in Hz. 
	 * @return min and max in source data units. Either may be NaN if it can't be read. 
	 */
	private double[] readRange() {
		double minV = parseRangeValue(minFreq.getText());
		double maxV = parseRangeValue(maxFreq.getText());
		if (isDisplayHz()) {
			double minHz = minV, maxHz = maxV;
			// highest frequency is the shortest quefrency. At or above the sample rate that's 0s.
			if (Double.isNaN(maxHz) || maxHz < 0) {
				minV = Double.NaN;
			}
			else if (maxHz == 0) {
				minV = Double.POSITIVE_INFINITY;
			}
			else {
				minV = maxHz >= getSourceSampleRate() ? 0 : 1. / maxHz;
			}
			// lowest frequency is the longest quefrency. 0Hz is the top of the cepstrum. 
			if (Double.isNaN(minHz) || minHz < 0) {
				maxV = Double.NaN;
			}
			else {
				maxV = minHz == 0 ? getSourceMaxValue() : 1. / minHz;
			}
		}
		return new double[] {minV, maxV};
	}
	
	private static double parseRangeValue(String text) {
		try {
			return Double.valueOf(text.trim());
		}
		catch (NumberFormatException | NullPointerException ex) {
			return Double.NaN;
		}
	}
	
	/**
	 * Switch a cepstrum range between seconds and Hz, converting the values 
	 * shown in the text fields. 
	 */
	private class UnitsListener implements ActionListener {
		
		private JComboBox<String> box;
		
		public UnitsListener(JComboBox<String> box) {
			this.box = box;
		}

		@Override
		public void actionPerformed(ActionEvent e) {
			if (settingUnits) {
				return;
			}
			boolean hz = box.getSelectedIndex() == UNITS_HZ;
			if (hz == showingHz) {
				return;
			}
			double[] range = readRange();
			showingHz = hz;
			updateUnitControls(minFreqUnits.getText());
			writeRange(range[0], range[1]);
		}
	}
	
	/**
	 * Format a min or max search value. Cepstrum data are in seconds with a typical
	 * maximum of around 0.01s, so a fixed number of decimal places would round
	 * these to 0. Use significant figures instead, and a locale independent format 
	 * so that the value can be read back with Double.valueOf. 
	 * @param value value to format
	 * @return formatted string
	 */
	private static String formatRangeValue(double value) {
		if (Double.isNaN(value) || Double.isInfinite(value)) {
			return "0";
		}
		return new BigDecimal(value).round(new MathContext(6)).stripTrailingZeros().toPlainString();
	}
	
	@Override
	public boolean getParams() {
		if (!sourcePanel.getParams(whistleToneParameters)) {
			return false;
		}
		if (whistleToneParameters.getChanOrSeqBitmap() == 0) {
			return showWarning("You must select at least one detection channel");
		}
		double[] range = readRange();
		if (Double.isNaN(range[0]) || Double.isNaN(range[1])) {
			return showWarning("Invalid " + (cepstrumSource && !showingHz ? "quefrency" : "frequency") + " search range");
		}
		if (isDisplayHz() && range[0] >= range[1]) {
			return showWarning("The minimum search frequency must be less than the maximum");
		}
		if (cepstrumSource) {
			whistleToneParameters.cepstrumRangeInHz = showingHz;
		}
		try {			
			whistleToneParameters.setMinFrequency(range[0]);
			whistleToneParameters.setMaxFrequency(range[1]);
			whistleToneParameters.minLength = Integer.valueOf(minLength.getText());
			whistleToneParameters.minPixels = Integer.valueOf(minPixels.getText());
			whistleToneParameters.maxCrossLength = Integer.valueOf(maxCrossLength.getText());
		}
		catch (NumberFormatException e) {
			return false;
		}
		whistleToneParameters.keepShapeStubs = !removeStubs.isSelected();
		if (connectType.getSelectedIndex() == 1) {
			whistleToneParameters.setConnectType(8);
		}
		else {
			whistleToneParameters.setConnectType(4);
		}
		whistleToneParameters.fragmentationMethod = fragmentation.getSelectedIndex();
		if (!spectrogramNoiseDialogPanel.getParams(whistleToneParameters.getSpecNoiseSettings())) {
			return false;
		}
//		PamDataBlock dataSource = sourcePanel.getSource();
//		if (dataSource != null) {
//			whistleToneParameters.dataSource = dataSource.getDataName();
//			whistleToneParameters.channelList = dataSource.getChannelMap();
//		}
		boolean ok = checkMethods();
		if (!ok) {
			String msg = "For the Whistle and tone detector to work, you must use \n" +
					"the following spectrogram noise reduction methods:\n" +
					"Median filter\n" +
					"Average Subtraction\n" +
					"Thresholding\n";
			return showWarning(msg);
		}

		/*
		 * Deep learning masks (e.g. DeepWhistle) already remove the noise, so extra
		 * spectrogram noise reduction generally makes the output worse. Warn, but let
		 * the user carry on if they want to.
		 */
		if (isAISource() && spectrogramNoiseDialogPanel.isAnyMethodSelected()) {
			String msg = "<html>The source of this Whistle and Moan detector is a DeepWhistle (deep learning) mask, " +
					"and spectrogram noise reduction methods are selected.<br><br>" +
					"DeepWhistle models generally should not be used with noise reduction methods. " +
					"Consider unticking the methods in the Noise and Thresholding tab.<br><br>" +
					"Press OK to keep these settings anyway, or Cancel to go back and change them.</html>";
			int ans = WarnOnce.showWarning(this, "Whistle and Moan Detector: DeepWhistle source", msg, WarnOnce.OK_CANCEL_OPTION);
			if (ans == WarnOnce.CANCEL_OPTION) {
				return false;
			}
		}
		
		return ok;
	}
	
	private void enableControls() {
		maxCrossLength.setEnabled(fragmentation.getSelectedIndex() == WhistleToneParameters.FRAGMENT_RELINK);
	}
	
	/**
	 * check that the right noise reduction methods have been selected. 
	 * @return true if enough noise reduction is in place. 
	 */
	private boolean checkMethods() {
		if (isCepstrumSource()) {
			return true; //no obligatory methods
		}
		// The methods we really need are numbers  0, 1 and 3
		// the Gaussian smoothing is optional. 
		
		if (isAISource()) {
			return true; //no obligatory methods
		}
		
		int[] required = {0, 1, 3};
		for (int i = 0; i < required.length; i++) {
			if (!spectrogramNoiseDialogPanel.hasProcessed(required[i])) {
				return false;
			}
		}
		return true;
	}
	
	private boolean isAISource() {
		//Add other AI based FFT processes here if they are added in the future.
		return isParentProcess(MaskedFFTProcess.class);

	}

	private boolean isCepstrumSource() {
		return isParentProcess(CepstrumProcess.class);
	}

	/**
	 * Find out if the source of data is a cepstrum, not a spectrogram.
	 * @return true if a parent process is a cepstrum. 
	 */
	private boolean isParentProcess(Class<?> sourceClass) {
		if (whistleToneParameters == null || whistleToneParameters.getDataSource() == null) {
			return false;
		}

		PamDataBlock sourceData = PamController.getInstance().getDataBlock(FFTDataUnit.class, 
				whistleToneParameters.getDataSource());
		int n = 0;
		while (sourceData != null) {
			if (++n > 100) {
				return false; // stuck in a loop
			}
			PamProcess process = sourceData.getParentProcess();
			if (process == null) {
				return false;
			}
			if (sourceClass.isInstance(process)) {
				return true;
			}
			else {
				sourceData = process.getParentDataBlock();
			}
		}
		
		return false;
	}
	

	@Override
	public void restoreDefaultSettings() {
		// leave the source alone and set other parameters dependent on the 
		// selected source. 
		PamDataBlock dataSource = sourcePanel.getSource();
		if (dataSource == null) {
			return;
		}
		WhistleToneParameters dummyParams = new WhistleToneParameters();
		whistleToneParameters.setDataSource(dataSource.getDataName());
		whistleToneParameters.setMinFrequency(0);
		whistleToneParameters.setMaxFrequency(whistleMoanControl.getWhistleToneProcess().getSampleRate()/2);
		whistleToneParameters.setConnectType(dummyParams.getConnectType());
		whistleToneParameters.minLength = dummyParams.minLength;
		whistleToneParameters.minPixels = dummyParams.minPixels;
		whistleToneParameters.fragmentationMethod = dummyParams.fragmentationMethod;
		whistleToneParameters.maxCrossLength = dummyParams.maxCrossLength;
		
		SpectrogramNoiseSettings sns = new SpectrogramNoiseSettings();
		for (int i = 0; i < 4; i++) {
			sns.setRunMethod(i, true);
		}
		whistleToneParameters.setSpecNoiseSettings(sns);
		setParams();
//		spectrogramNoiseDialogPanel.setParams(sns);
		// may have inadvertently turned on stuff that's already run, so 
		// call the enable function to sort it out
		spectrogramNoiseDialogPanel.enableControls();
	}
	
	private class FragmentationListener implements ActionListener {
		@Override
		public void actionPerformed(ActionEvent arg0) {
			enableControls();
		}
	}

}
