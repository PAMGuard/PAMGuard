package serialComms;

import java.util.Comparator;

public class PortComparator implements Comparator<String> {

	@Override
	public int compare(String o1, String o2) {
		int n1 = stripNumber(o1);
		int n2 = stripNumber(o2);
		if (n2 != n1) {
			return n1-n2;
		}
		return o1.compareTo(o2); // revert to string comparison.
	}
	
	public int stripNumber(String portName) {
		String numb = portName.replaceAll("[^0-9]", "");
		try {
			return Integer.valueOf(numb);
		}
		catch (Exception e) {
			return 0;
		}
	}

}
