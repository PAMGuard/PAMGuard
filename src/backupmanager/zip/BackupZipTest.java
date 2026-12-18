package backupmanager.zip;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.stream.Stream;

import PamUtils.PamCalendar;

/*
 * test running backup to zip files, adding more files as required. 
 */
public class BackupZipTest {

	String opFold = "C:\\PAMGuardTest\\Backup";
	String tstSrc = "C:\\ProjectData\\RobRiver\\Y7\\binary\\20261029"; // source of some test files.  

	public static void main(String[] args) {
		new BackupZipTest().run();
	}

	private void run() {
		String opFile = String.format("%s\\Test%s.zip", opFold, PamCalendar.formatFileDateTime(System.currentTimeMillis(), false));
//		System.out.println("Write to test file " + opFile);
		FileSystem zipFs = getZipFile(opFile);
		
		Path opPath = new File(opFile).toPath();

		Path pathInZip = zipFs.getPath("\\SomeTextFile.txt");
//		zipFs.get
		System.out.println("Example path " + pathInZip.toString());
		
		try {
			Stream<Path> srcFiles = Files.list(new File(tstSrc).toPath());
			Iterator<Path> it = srcFiles.iterator();
			while (it.hasNext()) {
				Path aPath = it.next();
				System.out.println("Add file " + aPath.toString());
				Files.copy(aPath, opPath, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			// TODO Auto-generated catch block
			e.printStackTrace();
		}
	}

	FileSystem getZipFile(String opFile) {
		File op = new File(opFile);
		boolean exists = op.exists();
		FileSystem zipfs = null;
		if (exists == false) {
			Map<String, String> env = new HashMap<>(); 
			env.put("create", "true");
			// using https://docs.oracle.com/javase/7/docs/technotes/guides/io/fsp/zipfilesystemprovider.html
			try {
				URI uri = op.toURI();
				uri = URI.create("jar:"+uri.toString());
				System.out.println("URI: " + uri);
				zipfs = FileSystems.newFileSystem(uri, env);
			} catch (Exception e) {
				// TODO Auto-generated catch block
				e.printStackTrace();
			}
		}
//		else {
//			Map<String, String> env = new HashMap<>(); 
////			env.put("create", "false");
//			env.put("read", "true");
//			env.put("write", "true");
//			// locate file system by using the syntax 
//			// defined in java.net.JarURLConnection
//			//	        String path = opFile.replace('\\', '/');
//			//	        System.out.println("Path: " + path);
//			try {
//				URI uri = op.toURI();
//				uri = URI.create("jar:"+uri.toString());
//				System.out.println("URI: " + uri);
//				zipfs = FileSystems.newFileSystem(uri, env);
//			} catch (Exception e) {
//				// TODO Auto-generated catch block
//				e.printStackTrace();
//			}
//		}
		return zipfs;
	}

}
