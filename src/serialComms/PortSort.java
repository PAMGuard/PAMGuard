package serialComms;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;

/**
 * Static function to sort serial ports by number, not by alphabet. 
 */
public class PortSort {

	public static String[] sortPorts(String[] ports) {
		if (ports == null) {
			return null;
		}
		// first put into a list. 
		ArrayList<String> portList = new ArrayList();
		for (int i = 0; i < ports.length; i++) {
			portList.add(ports[i]);
		}
		sortPorts(portList);
		//  then take them out again. 
		String[] newP = new String[ports.length];
		for (int i = 0; i < ports.length; i++) {
			newP[i] = portList.get(i);
		}
		return newP;
	}

	private static void sortPorts(ArrayList<String> portList) {
		Collections.sort(portList, new PortComparator());
	}
	
}

