// SPDX-License-Identifier: GPL-3.0-or-later
package test.rocca;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;

import org.junit.jupiter.api.Test;

import rocca.RoccaParameters;

/**
 * Setting the Rocca output directory and statistics files from code.
 */
public class RoccaParametersTest {

	private static final File DIRECTORY = new File("roccaOutput");
	private static final File CONTOUR_STATS = new File("contours", "ContourStats.csv");
	private static final File SIGHTING_STATS = new File("sightings", "SightingStats.csv");

	private static final File DEFAULT_DIRECTORY = new RoccaParameters().getRoccaOutputDirectory();
	private static final File DEFAULT_CONTOUR_STATS = new RoccaParameters().getRoccaContourStatsOutputFilename();
	private static final File DEFAULT_SIGHTING_STATS = new RoccaParameters().getRoccaSightingStatsOutputFilename();

	/** Changing the directory leaves both statistics files where they were. */
	@Test
	public void setsOnlyOutputDirectory() {
		RoccaParameters params = new RoccaParameters();
		params.setRoccaOutputDirectory(DIRECTORY);
		assertOutputs(params, DIRECTORY, DEFAULT_CONTOUR_STATS, DEFAULT_SIGHTING_STATS);
	}

	@Test
	public void setsOnlyContourStatsFile() {
		RoccaParameters params = new RoccaParameters();
		params.setRoccaContourStatsOutputFilename(CONTOUR_STATS);
		assertOutputs(params, DEFAULT_DIRECTORY, CONTOUR_STATS, DEFAULT_SIGHTING_STATS);
	}

	@Test
	public void setsOnlySightingStatsFile() {
		RoccaParameters params = new RoccaParameters();
		params.setRoccaSightingStatsOutputFilename(SIGHTING_STATS);
		assertOutputs(params, DEFAULT_DIRECTORY, DEFAULT_CONTOUR_STATS, SIGHTING_STATS);
	}

	/**
	 * Statistics files are kept as given when the directory changes, whether they
	 * are bare file names or inside the previous directory.
	 */
	@Test
	public void statsFilesAreKeptWhenDirectoryChanges() {
		File newDirectory = new File("newOutput");
		File[][] statsFiles = {
				{new File("ContourStats.csv"), new File("SightingStats.csv")},
				{new File(DIRECTORY, "ContourStats.csv"), new File(DIRECTORY, "SightingStats.csv")}
		};
		for (File[] stats : statsFiles) {
			RoccaParameters params = new RoccaParameters();
			params.setRoccaOutputDirectory(DIRECTORY);
			params.setRoccaContourStatsOutputFilename(stats[0]);
			params.setRoccaSightingStatsOutputFilename(stats[1]);
			assertOutputs(params, DIRECTORY, stats[0], stats[1]);

			params.setRoccaOutputDirectory(newDirectory);
			assertOutputs(params, newDirectory, stats[0], stats[1]);
		}
	}

	/** Settings are cloned when they are restored, so a clone must keep its own paths. */
	@Test
	public void cloneKeepsItsOwnPaths() {
		RoccaParameters original = configured();
		RoccaParameters copy = original.clone();
		assertOutputs(copy, DIRECTORY, CONTOUR_STATS, SIGHTING_STATS);

		copy.setRoccaOutputDirectory(new File("other"));
		copy.setRoccaContourStatsOutputFilename(new File("otherContours.csv"));
		copy.setRoccaSightingStatsOutputFilename(new File("otherSightings.csv"));
		assertOutputs(original, DIRECTORY, CONTOUR_STATS, SIGHTING_STATS);
	}

	@Test
	public void instancesAreIndependent() {
		RoccaParameters other = new RoccaParameters();
		configured();
		assertOutputs(other, DEFAULT_DIRECTORY, DEFAULT_CONTOUR_STATS, DEFAULT_SIGHTING_STATS);
	}

	/** Paths survive serialization, which is how settings are saved. */
	@Test
	public void pathsSurviveSerialization() throws Exception {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
			out.writeObject(configured());
		}
		try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
			assertOutputs((RoccaParameters) in.readObject(), DIRECTORY, CONTOUR_STATS, SIGHTING_STATS);
		}
	}

	private static RoccaParameters configured() {
		RoccaParameters params = new RoccaParameters();
		params.setRoccaOutputDirectory(DIRECTORY);
		params.setRoccaContourStatsOutputFilename(CONTOUR_STATS);
		params.setRoccaSightingStatsOutputFilename(SIGHTING_STATS);
		return params;
	}

	private static void assertOutputs(RoccaParameters params, File directory, File contourStats, File sightingStats) {
		assertEquals(directory, params.getRoccaOutputDirectory());
		assertEquals(contourStats, params.getRoccaContourStatsOutputFilename());
		assertEquals(sightingStats, params.getRoccaSightingStatsOutputFilename());
	}
}
