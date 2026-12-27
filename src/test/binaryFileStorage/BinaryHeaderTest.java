package test.binaryFileStorage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

import org.junit.jupiter.api.Test;

import binaryFileStorage.BinaryHeader;

/**
 * The length at the start of a binary file header should lead to the next
 * record. The fields are read here one by one, since BinaryHeader.readHeader
 * ignores the length.
 * <p>
 * 2026-12-27 Added with the correction to the header length.
 */
public class BinaryHeaderTest {

	/** Plain names, with no extra information. */
	@Test
	public void asciiLength() throws IOException {
		checkHeader(107, "2.02.17", "CORE", "Click Detector", "Click Detector", "Clicks", null);
	}

	/** An empty extra block is written the same way as none. */
	@Test
	public void emptyExtraInfo() throws IOException {
		checkHeader(107, "2.02.17", "CORE", "Click Detector", "Click Detector", "Clicks", new byte[0]);
	}

	/**
	 * Characters which writeUTF stores in more than one byte: two for an accent
	 * or a zero, three for the kanji and six for the whale.
	 */
	@Test
	public void multibyteLength() throws IOException {
		checkHeader(98, "2.02.17\u00e9", "C\0RE", "D\u00e9tecteur", "\u9be8", "\uD83D\uDC0B",
				new byte[] {1, 2, 3});
	}

	/** Write a header between two other records, then check its fields and length. */
	private void checkHeader(int expectedLength, String version, String branch, String type, String name,
			String stream, byte[] extraInfo) throws IOException {
		BinaryHeader header = new BinaryHeader(type, name, stream, 7);
		header.setPamguardVersion(version);
		header.setPamguardBranch(branch);
		header.setDataDate(1000);
		header.setAnalysisDate(2000);
		header.setFileStartSample(3000);
		header.setExtraInfo(extraInfo);

		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		DataOutputStream dos = new DataOutputStream(bytes);
		dos.writeLong(-99); // the record before
		int start = dos.size();
		assertTrue(header.writeHeader(dos));
		int written = dos.size() - start;
		dos.writeInt(16); // the record after, a module header
		dos.writeInt(-3);

		DataInputStream dis = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
		assertEquals(-99, dis.readLong());
		int length = dis.readInt();
		assertEquals(-1, dis.readInt());
		assertEquals(7, dis.readInt());
		assertEquals("PAMGUARDDATA", new String(dis.readNBytes(12), "US-ASCII"));
		assertEquals(version, dis.readUTF());
		assertEquals(branch, dis.readUTF());
		assertEquals(1000, dis.readLong());
		assertEquals(2000, dis.readLong());
		assertEquals(3000, dis.readLong());
		assertEquals(type, dis.readUTF());
		assertEquals(name, dis.readUTF());
		assertEquals(stream, dis.readUTF());
		byte[] expectedExtra = extraInfo == null ? new byte[0] : extraInfo;
		assertEquals(expectedExtra.length, dis.readInt());
		assertArrayEquals(expectedExtra, dis.readNBytes(expectedExtra.length));
		assertEquals(16, dis.readInt());
		assertEquals(-3, dis.readInt());
		assertEquals(0, dis.available());

		assertEquals(expectedLength, written);
		assertEquals(written, length, "length in header");
	}
}
