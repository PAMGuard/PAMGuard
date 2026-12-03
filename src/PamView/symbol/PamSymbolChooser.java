package PamView.symbol;

import java.awt.Color;
import java.awt.Window;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.ListIterator;

import PamView.GeneralProjector;
import PamView.PamColors;
import PamView.PamSymbol;
import PamView.symbol.legend.LegendSymbolData;
import PamView.symbol.legend.SymbolLegend;
import PamView.symbol.modifier.SymbolModType;
import PamView.symbol.modifier.SymbolModifier;
import PamguardMVC.PamDataBlock;
import PamguardMVC.PamDataUnit;
import pamViewFX.fxNodes.PamSymbolFX;
import pamViewFX.symbol.FXSymbolOptionsPane;

/**
 * Manage symbol choices for a single display and datablock. 
 * @author dg50
 *
 */
abstract public class PamSymbolChooser {
	
	private PamDataBlock pamDataBlock;
	private String displayName;
	private PamSymbolManager pamSymbolManager;
	private GeneralProjector projector;

	private ArrayList<SymbolModifier> symbolModifiers = new ArrayList<>();
	
	public PamSymbolChooser(PamSymbolManager pamSymbolManager, PamDataBlock pamDataBlock, String displayName, GeneralProjector projector) {
		super();
		this.pamSymbolManager = pamSymbolManager;
		this.pamDataBlock = pamDataBlock;
		this.displayName = displayName;
		this.projector = projector;
	}

	/**
	 * Get the symbol choice for a data unit. e.g. clicks 
	 * @param projector
	 * @param dataUnit
	 * @return
	 */
	public abstract SymbolData getSymbolChoice(GeneralProjector projector, PamDataUnit dataUnit);


	/**
	 * Adapt a symbol's colours to the colour scheme the user has selected.
	 * <p>
	 * This is the one place every display goes through to turn a
	 * {@link SymbolData} into something drawable, so it's the one place which has
	 * to know that black symbols are invisible on the dark schemes. The stored
	 * {@link SymbolData} is never modified - the symbol options dialogs go on
	 * showing (and saving) the colour the user actually chose - so switching back
	 * to a light scheme puts the black symbols straight back.
	 *
	 * @param symbolData the symbol as chosen by the modifiers, may be null
	 * @return symbol data to draw with, the same object if nothing needs changing.
	 * @see PamColors#adaptSymbolColour(Color)
	 */
	public static SymbolData adaptToColourScheme(SymbolData symbolData) {
		if (symbolData == null) {
			return null;
		}
		PamColors pamColours = PamColors.getInstance();
		Color fillColour = pamColours.adaptSymbolColour(symbolData.getFillColor());
		Color lineColour = pamColours.adaptSymbolColour(symbolData.getLineColor());
		if (fillColour == symbolData.getFillColor() && lineColour == symbolData.getLineColor()) {
			return symbolData;
		}
		SymbolData adapted = symbolData.clone();
		adapted.setFillColor(fillColour);
		adapted.setLineColor(lineColour);
		return adapted;
	}

	/**
	 * Check whether two symbol data objects draw the same symbol.
	 * @param a - symbol data.
	 * @param b - symbol data.
	 * @return true if the symbol type, size, line thickness, fill and colours are the same.
	 */
	private static boolean sameSymbolData(SymbolData a, SymbolData b) {
		if (a == b) return true;
		if (a == null || b == null) return false;
		return a.symbol == b.symbol && a.width == b.width && a.height == b.height
				&& a.lineThickness == b.lineThickness && a.fill == b.fill
				&& a.getFillColor().equals(b.getFillColor()) && a.getLineColor().equals(b.getLineColor());
	}

	private SymbolData lastSymbolDataFX;
	private SymbolData lastSymbolDataCopyFX;
	private PamSymbolFX lastSymbolFX;
	private int lastSchemeVersionFX = -1;

	public PamSymbolFX getPamSymbolFX(GeneralProjector projector, PamDataUnit dataUnit) {
		SymbolData symbolData = getSymbolChoice(projector, dataUnit);
		/*
		 * The cache is keyed on the symbol data the modifiers came up with, which
		 * doesn't change when the colour scheme does, so the scheme has to be part of
		 * the key as well or the display would keep drawing the old scheme's colours.
		 */
		int schemeVersion = PamColors.getInstance().getColourSchemeVersion();
		/*
		 * The symbol data is often the same object every time (e.g. the fixed symbol when no
		 * modifier changes it) and the symbol options pane edits that object in place, so the
		 * contents have to be compared too, otherwise a new colour is never drawn.
		 */
		if (symbolData == lastSymbolDataFX && sameSymbolData(symbolData, lastSymbolDataCopyFX)
				&& schemeVersion == lastSchemeVersionFX && lastSymbolFX != null) {
			return lastSymbolFX;
		}
		lastSymbolDataFX = symbolData;
		lastSymbolDataCopyFX = symbolData == null ? null : symbolData.clone();
		lastSchemeVersionFX = schemeVersion;
		lastSymbolFX = new PamSymbolFX(adaptToColourScheme(symbolData));
		return lastSymbolFX;
	}
	
	private SymbolData lastSymbolData;
	private SymbolData lastSymbolDataCopy;
	private PamSymbol lastSymbol;
	private int lastSchemeVersion = -1;

	public PamSymbol getPamSymbol(GeneralProjector projector, PamDataUnit dataUnit) {
		SymbolData symbolData = getSymbolChoice(projector, dataUnit);
		int schemeVersion = PamColors.getInstance().getColourSchemeVersion();
		if (symbolData == lastSymbolData && sameSymbolData(symbolData, lastSymbolDataCopy)
				&& schemeVersion == lastSchemeVersion && lastSymbol != null) {
			return lastSymbol;
		}
		lastSymbolData = symbolData;
		lastSymbolDataCopy = symbolData == null ? null : symbolData.clone();
		lastSchemeVersion = schemeVersion;
		lastSymbol = new PamSymbol(adaptToColourScheme(symbolData));
		return lastSymbol;
	}

	/**
	 * @return the pamDataBlock
	 */
	public PamDataBlock getPamDataBlock() {
		return pamDataBlock;
	}

	/**
	 * @return the displayName
	 */
	public String getDisplayName() {
		return displayName;
	}

	/**
	 * Swing version of option pane. Panel which contains options to change symbol types and colours depending on detection type. 
	 * <br>Deprecated - use getSwingOptionsPanel(Window parent, GeneralProjector projector) 
	 * @param projector - the geenral projector
	 * @return the JavaFX options pane for symbols. 
	 */
	@Deprecated
	public SwingSymbolOptionsPanel getSwingOptionsPanel(GeneralProjector projector) {
		return getSwingOptionsPanel(null, projector);
	}
	
	/**
	 * Swing version of option pane. Panel which contains options to change symbol types and colours depending on detection type. 
	 * @param parent - parent AWT window / frame / dialog, etc. 
	 * @param projector - the general projector
	 * @return the JavaFX options pane for symbols. 
	 */
	public SwingSymbolOptionsPanel getSwingOptionsPanel(Window parent, GeneralProjector projector) {
		return null;
	}
	
	/**
	 * The JavaFX version of the option panel. Pane which contains options to change symbol types and colours depending on detection type. 
	 * @param projector - the geenral projector
	 * @return the JavaFX options pane for symbols. 
	 */
	public FXSymbolOptionsPane getFXOptionPane(GeneralProjector projector) {
		return null;
	}

	/**
	 * The generla projector associated with the symbol chooser. 
	 * @return the projector
	 */
	public GeneralProjector getProjector() {
		return projector;
	}
	
	/**
	 * Set the projector. Important for getting the right display options 
	 * such as line length on the map
	 * @param projector projector to set. 
	 */
	public void setProjector(GeneralProjector projector) {
		this.projector = projector;
	}

	/**
	 * Check to see if a symbol modifier of a given class already exists. 
	 * May have to change this so that it's by name since only one of each class is
	 * allowed in current system. 
	 * @param modifierClass
	 * @return
	 */
	public SymbolModifier hasSymbolModifier(SymbolModifier symbolModifier) {
		Class modifierClass = symbolModifier.getClass();
		for (SymbolModifier aMod : symbolModifiers) {
			if (aMod.getClass() == modifierClass && aMod.getName().equals(symbolModifier.getName())) {
				return aMod;
			}
		}
		return null;
	}
	
	/**
	 * Get the index of the symbol modifier of a given class. 
	 * @param modifierClass modifier class
	 * @return index, or -1 if it doesn't exist. 
	 */
	private int findSymbolModifier(Class modifierClass) {
		for (int i = 0; i < symbolModifiers.size(); i++) {
			if (symbolModifiers.get(i).getClass() == modifierClass) {
				return i;
			}
		}
		return -1;
	}
	
	/**
	 * Add a symbol modifier. Don't add if one of same class already exists. Generally
	 * this function is called from the symbol manager which will add the
	 * appropriate additional modifiers.
	 * @param symbolModifier
	 */
	public void addSymbolModifier(SymbolModifier symbolModifier) {
		addSymbolModifier(symbolModifier, false);
	}

	/**
	 * Add a symbol modifier. Don't add if one of same class already exists. Generally
	 * this function is called from the symbol manager which will add the
	 * appropriate additional modifiers.
	 * @param symbolModifier
	 * @param defaultOn true to turn on all of the modifiers options by default. Note that
	 * this is only a default: any settings which have been saved by the user will overwrite
	 * this once they are restored.
	 */
	public void addSymbolModifier(SymbolModifier symbolModifier, boolean defaultOn) {
		if (hasSymbolModifier(symbolModifier) != null) {
			return;
		}
		setDefaultOn(symbolModifier, defaultOn);
		symbolModifiers.add(symbolModifier);
	}

	/**
	 * Add a symbol modifier at a specific position in the list. Can be used to
	 * get a module specific modifier higher up the list, e.g. click type modifier
	 * coming before click event modifier.
	 * @param symbolModifier symbol modifier
	 * @param position position, 0 = first in list
	 */
	public void addSymbolModifier(SymbolModifier symbolModifier, int position) {
		addSymbolModifier(symbolModifier, position, false);
	}

	/**
	 * Add a symbol modifier at a specific position in the list. Can be used to
	 * get a module specific modifier higher up the list, e.g. click type modifier
	 * coming before click event modifier.
	 * @param symbolModifier symbol modifier
	 * @param position position, 0 = first in list
	 * @param defaultOn true to turn on all of the modifiers options by default. Note that
	 * this is only a default: any settings which have been saved by the user will overwrite
	 * this once they are restored.
	 */
	public void addSymbolModifier(SymbolModifier symbolModifier, int position, boolean defaultOn) {
		if (hasSymbolModifier(symbolModifier) != null) {
			return;
		}
		setDefaultOn(symbolModifier, defaultOn);
		int pos = Math.min(symbolModifiers.size(), position);

		symbolModifiers.add(pos, symbolModifier);
	}

	/**
	 * Add a symbol modifier directly after a different symbol modifier of a given class.
	 * Can use this function to put a symbol modifier as a specific position in the list.
	 * If a modifier of the other class can't be found, it will be put at the end of the list.
	 * @param symbolModifier Symbol modifier
	 * @param insertAfter Class of the symbol modifier that should be immediately before this one.
	 */
	public void addSymbolModifier(SymbolModifier symbolModifier, Class insertAfter) {
		addSymbolModifier(symbolModifier, insertAfter, false);
	}

	/**
	 * Add a symbol modifier directly after a different symbol modifier of a given class.
	 * Can use this function to put a symbol modifier as a specific position in the list.
	 * If a modifier of the other class can't be found, it will be put at the end of the list.
	 * @param symbolModifier Symbol modifier
	 * @param insertAfter Class of the symbol modifier that should be immediately before this one.
	 * @param defaultOn true to turn on all of the modifiers options by default. Note that
	 * this is only a default: any settings which have been saved by the user will overwrite
	 * this once they are restored.
	 */
	public void addSymbolModifier(SymbolModifier symbolModifier, Class insertAfter, boolean defaultOn) {
		int modPos = findSymbolModifier(insertAfter);
		if (modPos >= 0) {
			// put at position
			addSymbolModifier(symbolModifier, modPos, defaultOn);
		}
		else {
			// put at end
			addSymbolModifier(symbolModifier, defaultOn);
		}
	}

	/**
	 * Turn on every option the modifier is capable of modifying. This only sets the
	 * modifiers default parameters, which are used until (and unless) settings saved
	 * by the user are restored on top of them, so it will never override a user selection.
	 * @param symbolModifier symbol modifier
	 * @param defaultOn true to switch everything on. False leaves the modifiers own defaults alone.
	 */
	private void setDefaultOn(SymbolModifier symbolModifier, boolean defaultOn) {
		if (defaultOn == false) {
			return;
		}
		symbolModifier.getSymbolModifierParams().modBitMap = symbolModifier.getModifyableBits();
	}
	
	/**
	 * Get the full list of symbol modifiers. don't add to them here though, 
	 * this is just for use in the dialog and other internal functions. 
	 * @return full list of symbol modifiers. 
	 */
	public ArrayList<SymbolModifier> getSymbolModifiers() {
		return symbolModifiers;
	}
	
	/**
	 * Remove a symbol modifier based on it's class. 
	 * @param modifierClass
	 * @return true if it existed. 
	 */
	public boolean removeSymbolModifier(Class modifierClass) {
		ListIterator<SymbolModifier> iter = symbolModifiers.listIterator();
		while (iter.hasNext()) {
			SymbolModifier symbolModifier = iter.next();
			if (symbolModifier.getClass() == modifierClass) {
				iter.remove();
				return true;
			}
		}
		return false;
	}

	/**
	 * Get the symbol modifiers which are currently in use, in the order in which
	 * they are applied, i.e. the last one in the list has the final say.
	 * @return list of active symbol modifiers.
	 */
	protected List<SymbolModifier> getActiveSymbolModifiers() {
		ArrayList<SymbolModifier> active = new ArrayList<>();
		for (SymbolModifier modifier : symbolModifiers) {
			if (modifier.getSymbolModifierParams().modBitMap != 0) {
				active.add(modifier);
			}
		}
		return active;
	}

	/**
	 * Get the symbol drawn when no modifier changes anything. This is used for the
	 * default entry in the legend and for the properties of legend symbols which
	 * a modifier doesn't change.
	 * @return the default symbol.
	 */
	protected SymbolData getLegendDefaultSymbol() {
		return new SymbolData();
	}

	/**
	 * Get the legends for the symbol modifiers which have a visible effect on the
	 * display, in the order the modifiers are applied.
	 * <p>
	 * Modifiers are applied in order, so a modifier which changes every data unit
	 * (see {@link SymbolModifier#isModifyAll()}) hides whatever earlier modifiers
	 * did to the same symbol properties. Legends are therefore only returned for
	 * modifiers which still change something once this is accounted for and the
	 * fill / line / shape flags of each legend only show what is still changed.
	 * Legend symbols have the properties their modifier doesn't change replaced
	 * with those of the default symbol, so they look like what's drawn.
	 * <p>
	 * A "Default" legend is added at the top if some data units might still be drawn
	 * in the default symbol's colours.
	 * @return ordered list of symbol legends. May be empty, never null.
	 */
	public List<SymbolLegend> getSymbolLegends() {
		List<SymbolModifier> active = getActiveSymbolModifiers();
		SymbolData defaultSymbol = getLegendDefaultSymbol();
		LinkedList<SymbolLegend> legends = new LinkedList<>();
		int coveredBits = 0;
		// work backwards since later modifiers overwrite earlier ones.
		for (int i = active.size()-1; i >= 0; i--) {
			SymbolModifier modifier = active.get(i);
			int modBits = modifier.getSymbolModifierParams().modBitMap & SymbolModType.EVERYTHING;
			int visibleBits = modBits & ~coveredBits;
			if (modifier.isModifyAll()) {
				coveredBits |= modBits;
			}
			if (visibleBits == 0) {
				continue;
			}
			SymbolLegend legend;
			try {
				legend = modifier.getSymbolLegend();
			}
			catch (Exception e) {
				// don't let one bad modifier stop the rest of the legend being shown.
				System.err.println("Error creating symbol legend for " + modifier.getName() + ": " + e.getMessage());
				legend = new SymbolLegend(modifier.getName());
			}
			if (legend == null) {
				continue;
			}
			legend.setModBits(visibleBits);
			List<LegendSymbolData> symbols = legend.getSymbols();
			for (int s = 0; s < symbols.size(); s++) {
				symbols.set(s, maskLegendSymbol(symbols.get(s), visibleBits, defaultSymbol));
			}
			legends.addFirst(legend);
		}
		int defaultBits = SymbolModType.EVERYTHING & ~coveredBits;
		if (legends.isEmpty() || (defaultBits & (SymbolModType.FILLCOLOUR | SymbolModType.LINECOLOUR)) != 0) {
			SymbolLegend defaultLegend = new SymbolLegend("Default",
					new LegendSymbolData(defaultSymbol, legends.isEmpty() ? "All" : "Other"));
			defaultLegend.setModBits(defaultBits);
			// the default symbol is the starting point the modifiers are applied to, so goes first.
			legends.addFirst(defaultLegend);
		}
		return legends;
	}

	/**
	 * Get a string which changes whenever the active modifiers, their order or
	 * what they modify changes. Displays can compare this with the value they
	 * had when they last created their legend to see if it needs recreating.
	 * @return legend state string.
	 */
	public String getLegendState() {
		StringBuilder sb = new StringBuilder();
		for (SymbolModifier modifier : getActiveSymbolModifiers()) {
			sb.append(modifier.getName()).append(':').append(modifier.getSymbolModifierParams().modBitMap).append(';');
		}
		return sb.toString();
	}

	/**
	 * Replace the properties of a legend symbol which aren't being modified with
	 * those of the default symbol.
	 * @param legendSymbol - the legend symbol as produced by the modifier.
	 * @param modBits - the properties which are being modified.
	 * @param defaultSymbol - the default symbol.
	 * @return a masked copy of the legend symbol.
	 */
	private LegendSymbolData maskLegendSymbol(LegendSymbolData legendSymbol, int modBits, SymbolData defaultSymbol) {
		LegendSymbolData masked = legendSymbol.clone();
		if ((modBits & SymbolModType.SHAPE) == 0) {
			masked.symbol = defaultSymbol.symbol;
		}
		if ((modBits & SymbolModType.FILLCOLOUR) == 0) {
			masked.setFillColor(defaultSymbol.getFillColor());
			masked.fill = defaultSymbol.fill;
		}
		if ((modBits & SymbolModType.LINECOLOUR) == 0) {
			masked.setLineColor(defaultSymbol.getLineColor());
		}
		return masked;
	}

	abstract public void setSymbolOptions(PamSymbolOptions symbolOptions);
	
	abstract public PamSymbolOptions getSymbolOptions();

}
