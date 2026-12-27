package PamUtils.worker.filelist;

import java.io.File;

/**
 * Has a single callback to get the results of a file list worker. 
 * @author dg50
 *
 */
public interface FileListUser<T extends File> {

	/**
	 * Callback when task is complete with a list of files, possibly with enhanced data fields. 
	 * @param fileListData
	 */
	public void newFileList(FileListData<T> fileListData);

	/**
	 * Callback when the files could not be listed because of an exception or error, which
	 * will already have been reported by the PamWorker. Does nothing by default.
	 * <p>Added 2026-12-27 for issue 281.
	 */
	public default void fileListFailed() {
	}
	
}
