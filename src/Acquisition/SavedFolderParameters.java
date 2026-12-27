package Acquisition;

import java.util.ArrayList;

/**
 * Remembers the parameters which the Swing dialog can change in a live
 * FolderInputParameters object, so that they can be put back if the user cancels. The
 * same object is changed back, since other classes keep references to it.
 * <p>
 * Added 2026-12-27 for issue 281.
 */
public class SavedFolderParameters {

	private final FolderInputParameters params;

	private final ArrayList<String> recentFiles;

	private final ArrayList<String> recentFilesCopy;

	private final String[] selectedFiles;

	private final boolean subFolders;

	private final boolean mergeFiles;

	private final boolean repeatLoop;

	private final long skipStartFileTime;

	/**
	 * Remember the current values.
	 * @param params live parameters.
	 */
	public SavedFolderParameters(FolderInputParameters params) {
		this.params = params;
		recentFiles = params.recentFiles;
		recentFilesCopy = recentFiles == null ? null : new ArrayList<>(recentFiles);
		selectedFiles = copy(params.getSelectedFiles());
		subFolders = params.subFolders;
		mergeFiles = params.mergeFiles;
		repeatLoop = params.repeatLoop;
		skipStartFileTime = params.skipStartFileTime;
	}

	/**
	 * Put the remembered values back into the live parameters.
	 */
	public void restore() {
		params.recentFiles = recentFiles;
		if (recentFiles != null) {
			recentFiles.clear();
			recentFiles.addAll(recentFilesCopy);
		}
		params.setSelectedFiles(copy(selectedFiles));
		params.subFolders = subFolders;
		params.mergeFiles = mergeFiles;
		params.repeatLoop = repeatLoop;
		params.skipStartFileTime = skipStartFileTime;
	}

	private static String[] copy(String[] names) {
		return names == null ? null : names.clone();
	}
}
