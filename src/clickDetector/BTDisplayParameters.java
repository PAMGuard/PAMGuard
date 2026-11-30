package clickDetector;

import java.io.Serializable;

import PamModel.parametermanager.ManagedParameters;
import PamModel.parametermanager.PamParameterSet;
import PamModel.parametermanager.PamParameterSet.ParameterSetType;
import PamView.panel.CornerLayoutContraint;
import PamguardMVC.PamDataUnit;
import clickDetector.tdPlots.ClickSymbolOptions;

public class BTDisplayParameters implements Serializable, Cloneable, ManagedParameters {

	static public final long serialVersionUID = 2;
	
	static public final int DISPLAY_BEARING   = 0;
	static public final int DISPLAY_ICI       = 1;
	static public final int DISPLAY_AMPLITUDE = 2;
	static public final int DISPLAY_SLANT = 3;
	static public final int DISPLAY_DUAL = 4;  // stacked bearing + slant angle
	static public final int DISPLAY_FUSED = 5; // overlaid bearing + slant angle

	// Overlaid (DISPLAY_FUSED) sub-modes, cycled with Space or Tab.
	static public final int FUSED_BOTH = 0;
	static public final int FUSED_BEARING_ONLY = 1;
	static public final int FUSED_SLANT_ONLY = 2;
	public static final String[] fusedModeNames = {"Bearing and slant angle", "Bearing only", "Slant angle only"};
	
	//make legacy flags the same as the current flags. 
	static public final int COLOUR_BY_TRAIN = ClickSymbolOptions.COLOUR_BY_SUPERDET;
	static public final int COLOUR_BY_SPECIES = ClickSymbolOptions.COLOUR_SPECIAL;
	static public final int COLOUR_BY_TRAINANDSPECIES = ClickSymbolOptions.COLOUR_SUPERDET_THEN_SPECIAL;
	static public final int COLOUR_BY_HYDROPHONE = ClickSymbolOptions.COLOUR_HYDROPHONE;

	public static final String[] colourNames = {"Click Train", "Click Type", "Train then Type", "Hydrophone"};
	public static final String[] angleTypeNames = {"Relative to array", "Relative to vessel", "Relative to north"};
	
	/**
	 * Rotation options for angles. These should match the above angleTypeNames. 
	 */
	static public final int ROTATE_TOARRAY = 0; // no rotation, raw angles relative to the array
	static public final int ROTATE_TOVESSEL = 1; // fix pitch and roll, but leave the heading relative to the array
	static public final int ROTATE_TONORTH = 2; // rotate by heading pitch and roll. 
	
	
	// main BT display
	public int VScale = DISPLAY_BEARING;
	public double maxICI = 1;
	public double minICI = 0.001; // used on log scale only. 
	public double[] amplitudeRange = {60, 160};
	public int nBearingGridLines = 1;
	public int nAmplitudeGridLines = 0;
	public int nICIGridLines = 0;
//	public boolean showEchoes = true;
	public int minClickLength = 2, maxClickLength = 12;
	public int minClickHeight = 2, maxClickHeight = 12;
	private double timeRange = 10;
	public int displayChannels = 0;
	public boolean view360;
	public boolean amplitudeSelect = false;
//	public double minAmplitude = 0;
	public boolean showUnassignedICI = false;
//	public boolean showEventsOnly = false;
//	public boolean showANDEvents = true;
	public boolean logICIScale;
	public int angleRotation = ROTATE_TOARRAY;
	public int fusedMode = FUSED_BOTH;
	// Inverted so settings serialised before this field existed default to showing tethers.
	public boolean hideTethers = false;

	public static boolean isCombinedScale(int vScale) {
		return vScale == DISPLAY_DUAL || vScale == DISPLAY_FUSED;
	}
	
//	/*
//	 * Show all unidentified species.
//	 */
//	public boolean showNonSpecies = true;
	/*
	 * Show identified species
	 */
//	private boolean[] showSpeciesList;
	
	public int colourScheme = COLOUR_BY_TRAIN;
	
	public boolean showKey;

	/**
	 * Corner of the display the key is drawn in. One of the
	 * CornerLayoutContraint FIRST_LINE_START, FIRST_LINE_END, LAST_LINE_START
	 * or LAST_LINE_END values.
	 */
	public int keyPosition = CornerLayoutContraint.LAST_LINE_START;

	/**
	 * Get the corner of the display the key is drawn in. Settings saved before
	 * this option existed won't have a valid value, so these get the old default
	 * of bottom left.
	 * @return CornerLayoutContraint anchor for the key.
	 */
	public int getKeyPosition() {
		switch (keyPosition) {
		case CornerLayoutContraint.FIRST_LINE_START:
		case CornerLayoutContraint.FIRST_LINE_END:
		case CornerLayoutContraint.LAST_LINE_START:
		case CornerLayoutContraint.LAST_LINE_END:
			return keyPosition;
		default:
			return CornerLayoutContraint.LAST_LINE_START;
		}
	}
	
	/**
	 * Show little markers for tracked click angles down the sides of the display
	 */
	public boolean trackedClickMarkers = true;

	@Override
	public BTDisplayParameters clone() {
		try {
			return (BTDisplayParameters) super.clone();
		} catch (CloneNotSupportedException Ex) {
			Ex.printStackTrace();
		}
//		showSpeciesList = null;
		return null;
	}

	/**
	 * @return the timeRange
	 */
	public double getTimeRange() {
		if (timeRange <= 0) {
			timeRange = 20;
		}
		return timeRange;
	}

	/**
	 * @param timeRange the timeRange to set
	 */
	public void setTimeRange(double timeRange) {
		this.timeRange = timeRange;
	}

	/**
	 * @return the showSpeciesList
	 */
//	public boolean getShowSpecies(int speciesIndex) {
//		if (showSpeciesList != null && showSpeciesList.length > speciesIndex) {
//			return showSpeciesList[speciesIndex];
//		}
//		makeShowSpeciesList(speciesIndex);
//		return true;
//	}
//	private void makeShowSpeciesList(int maxIndex) {
//		if (showSpeciesList == null) {
//			showSpeciesList = new boolean[0];
//		}
//		else if (showSpeciesList.length > maxIndex) {
//			return;
//		}
//		int oldLength = showSpeciesList.length;
//		showSpeciesList = Arrays.copyOf(showSpeciesList, maxIndex + 1);
//		for (int i = oldLength; i <= maxIndex; i++) {
//			showSpeciesList[i] = true;
//		}
//	}

	/**
	 * @param showSpeciesList the showSpeciesList to set
	 */
//	public void setShowSpecies(int speciesIndex, boolean showSpecies) {
//		makeShowSpeciesList(speciesIndex);
//		showSpeciesList[speciesIndex] = showSpecies;
//	}
	
	@Override
	public PamParameterSet getParameterSet() {
		PamParameterSet ps = PamParameterSet.autoGenerate(this, ParameterSetType.DETECTOR);
//		try {
//			Field field = this.getClass().getDeclaredField("showSpeciesList");
//			ps.put(new PrivatePamParameterData(this, field) {
//				@Override
//				public Object getData() throws IllegalArgumentException, IllegalAccessException {
//					return showSpeciesList;
//				}
//			});
//		} catch (NoSuchFieldException | SecurityException e) {
//			e.printStackTrace();
//		}
		return ps;
	}
	
	public boolean shouldPlot(PamDataUnit dataUnit) {
		if (displayChannels > 0 && (displayChannels & dataUnit.getChannelBitmap()) == 0) {
			return false;
		}
		return true;
	}
	
	public int getDisplayChannels() {
		return this.displayChannels;
	}
	
	public void setDisplayChannels(int displayChannels) {
		this.displayChannels = displayChannels;
	}

}
