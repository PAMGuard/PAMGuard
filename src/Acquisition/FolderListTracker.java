package Acquisition;

import java.util.Arrays;

/**
 * Keeps track of which folder listing is the current one, and whether it has
 * finished or failed. Listings run in the background, and one which was started for an
 * earlier selection can finish after the user has selected something else.
 * <p>
 * Added 2026-12-27 for issue 281.
 */
public class FolderListTracker {

	/**
	 * A single listing of a set of files and folders.
	 */
	public static class Listing {

		private final String[] roots;

		private final boolean subFolders;

		private volatile boolean complete = false;

		private volatile boolean failed = false;

		private Listing(String[] roots, boolean subFolders) {
			this.roots = roots == null ? null : roots.clone();
			this.subFolders = subFolders;
		}
	}

	private volatile Listing current;

	/**
	 * Start a new listing, which replaces any earlier one.
	 * @param roots files and folders to list
	 * @param subFolders true if sub folders are included
	 * @return the new listing
	 */
	public Listing begin(String[] roots, boolean subFolders) {
		return current = new Listing(roots, subFolders);
	}

	/**
	 * Go back to an earlier listing. Any other listing is then out of date.
	 * @param listing earlier listing, or null if there wasn't one.
	 */
	public void restore(Listing listing) {
		current = listing;
	}

	/**
	 * @return the current listing, or null if nothing has been listed.
	 */
	public Listing getCurrent() {
		return current;
	}

	/**
	 * @return true if this is the most recently started listing.
	 */
	public boolean isCurrent(Listing listing) {
		return listing == current;
	}

	/**
	 * Mark a listing as finished, once its files are in use.
	 */
	public void finish(Listing listing) {
		listing.failed = false;
		listing.complete = true;
	}

	/**
	 * Mark a listing as failed, either because the files could not be listed or because
	 * the list could not be used. It will never be ready, so the user must select again.
	 */
	public void fail(Listing listing) {
		listing.complete = false;
		listing.failed = true;
	}

	/**
	 * @return true if this listing has failed, false if it has finished or is still running.
	 */
	public boolean hasFailed(Listing listing) {
		return listing != null && listing.failed;
	}

	/**
	 * @return true if this listing is still the current one and has finished.
	 */
	public boolean isReady(Listing listing) {
		return listing != null && listing == current && listing.complete;
	}

	/**
	 * @return true if the current listing has finished and was for the same selection.
	 */
	public boolean canReuse(String[] roots, boolean subFolders) {
		Listing listing = current;
		return isReady(listing) && listing.subFolders == subFolders && Arrays.equals(listing.roots, roots);
	}
}
