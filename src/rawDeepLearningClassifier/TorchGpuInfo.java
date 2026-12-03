package rawDeepLearningClassifier;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ai.djl.engine.Engine;
import ai.djl.util.cuda.CudaUtils;

/**
 * Diagnostics for the PyTorch (Deep Java Library) engine used by the deep
 * learning modules (the deep learning classifier and the Deep Whistle FFT
 * masks): which PyTorch version is bundled, which CUDA version it
 * needs, which GPU(s) the computer has and which build of PyTorch (CPU or CUDA)
 * was actually loaded.
 * <p>
 * DJL downloads the PyTorch native library the first time it is used. It picks
 * a CUDA build if it can find the CUDA runtime (cudart) of an installed CUDA
 * toolkit, otherwise the CPU build. Note that once a CUDA build has been chosen
 * every device, including the CPU, runs on that build - so if the CUDA build
 * cannot be loaded nothing works. {@link #getPyTorchEngine()} therefore retries
 * with the CPU build if the CUDA build fails to load.
 * <p>
 * The GPU queries run external commands (nvidia-smi, PowerShell, lspci or
 * system_profiler) so can take a second or so. Results are cached.
 *
 * @author Jamie Macaulay
 */
public final class TorchGpuInfo {

	/**
	 * Name of the DJL PyTorch engine.
	 */
	public static final String PYTORCH_ENGINE = "PyTorch";

	/**
	 * Environment variable / system property DJL reads to force a build of the
	 * PyTorch native library (e.g. "cpu" or "cu128").
	 */
	public static final String PYTORCH_FLAVOR = "PYTORCH_FLAVOR";

	/**
	 * GPU manufacturers we distinguish between.
	 */
	public enum GpuVendor {NVIDIA, AMD, INTEL, APPLE, OTHER}

	/**
	 * A graphics card found on the computer.
	 */
	public static class GpuDevice {

		public final String name;

		public final GpuVendor vendor;

		GpuDevice(String name) {
			this.name = name.trim();
			this.vendor = vendorOf(this.name);
		}

		@Override
		public String toString() {
			return name;
		}
	}

	private static List<GpuDevice> gpus;

	private static String nvidiaSmiCuda;

	private static String nvidiaDriver;

	private static boolean nvidiaSmiRun = false;

	/**
	 * The engine, once loaded.
	 */
	private static Engine engine;

	/**
	 * The error which stopped the engine loading (null if it loaded).
	 */
	private static Throwable engineError;

	/**
	 * True if the CUDA build failed and we fell back to the CPU build.
	 */
	private static boolean fellBackToCPU = false;

	/**
	 * The build which failed before the CPU fallback, e.g. "cu128".
	 */
	private static String failedFlavor;

	private TorchGpuInfo() {
	}

	/**
	 * The PyTorch version used. This is the version bundled with the DJL PyTorch
	 * engine unless overridden with the PYTORCH_VERSION environment variable, or
	 * the version actually loaded if the engine is running.
	 *
	 * @return the PyTorch version, e.g. "2.7.1".
	 */
	public static String getPyTorchVersion() {
		if (engine != null) {
			try {
				return engine.getVersion();
			}
			catch (Exception e) {
				//fall through
			}
		}
		String override = getEnvOrProperty("PYTORCH_VERSION");
		if (override != null) {
			return override;
		}
		return getEngineProperty("pytorch_version", "unknown");
	}

	/**
	 * @return the Deep Java Library version, e.g. "0.36.0".
	 */
	public static String getDJLVersion() {
		return getEngineProperty("djl_version", "unknown");
	}

	/**
	 * The CUDA version the GPU build of the given PyTorch version is compiled
	 * against. The NVIDIA driver must support at least this CUDA version (newer
	 * drivers are backwards compatible).
	 *
	 * @param pytorchVersion - the PyTorch version.
	 * @return the CUDA version, e.g. "12.8", or null if not known.
	 */
	public static String getRequiredCudaVersion(String pytorchVersion) {
		if (pytorchVersion == null) return null;
		if (pytorchVersion.startsWith("2.7")) return "12.8";
		if (pytorchVersion.startsWith("2.5")) return "12.4";
		if (pytorchVersion.startsWith("2.4")) return "12.4";
		if (pytorchVersion.startsWith("2.3")) return "12.1";
		if (pytorchVersion.startsWith("2.2")) return "12.1";
		if (pytorchVersion.startsWith("2.1")) return "12.1";
		if (pytorchVersion.startsWith("1.13")) return "11.7";
		return null;
	}

	/**
	 * @return the CUDA version needed by the bundled PyTorch, e.g. "12.8".
	 */
	public static String getRequiredCudaVersion() {
		return getRequiredCudaVersion(getPyTorchVersion());
	}

	/**
	 * The version of the CUDA toolkit runtime (cudart) DJL found. DJL only uses
	 * a CUDA build of PyTorch if it finds this, i.e. if a CUDA toolkit is
	 * installed and on the PATH (or CUDA_PATH is set on Windows).
	 *
	 * @return the CUDA runtime version, e.g. "12.8", or null if none was found.
	 */
	public static String getCudaRuntimeVersion() {
		try {
			if (!CudaUtils.hasCuda()) {
				return null;
			}
			int v = CudaUtils.getCudaVersion();
			return (v / 1000) + "." + ((v / 10) % 100);
		}
		catch (Throwable e) {
			return null;
		}
	}

	/**
	 * @return the number of CUDA GPUs DJL can see (0 if there is no CUDA runtime).
	 */
	public static int getCudaGpuCount() {
		try {
			return CudaUtils.getGpuCount();
		}
		catch (Throwable e) {
			return 0;
		}
	}

	/**
	 * The highest CUDA version the NVIDIA driver supports, read from the
	 * nvidia-smi header.
	 *
	 * @return the CUDA version or null if nvidia-smi is not available.
	 */
	public static synchronized String getDriverCudaVersion() {
		runNvidiaSmi();
		return nvidiaSmiCuda;
	}

	/**
	 * @return the NVIDIA driver version or null if nvidia-smi is not available.
	 */
	public static synchronized String getNvidiaDriverVersion() {
		runNvidiaSmi();
		return nvidiaDriver;
	}

	/**
	 * The graphics cards on this computer. NVIDIA cards are found with nvidia-smi,
	 * others with an operating system query.
	 *
	 * @return list of GPUs (may be empty, never null).
	 */
	public static synchronized List<GpuDevice> getGPUs() {
		if (gpus != null) {
			return gpus;
		}
		List<GpuDevice> found = new ArrayList<>();
		List<String> names = new ArrayList<>();

		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		if (os.contains("win")) {
			names.addAll(runCommand("powershell", "-NoProfile", "-Command",
					"(Get-CimInstance Win32_VideoController).Name"));
		}
		else if (os.contains("mac")) {
			for (String line : runCommand("system_profiler", "SPDisplaysDataType")) {
				line = line.trim();
				if (line.startsWith("Chipset Model:")) {
					names.add(line.substring("Chipset Model:".length()));
				}
			}
		}
		else {
			for (String line : runCommand("lspci")) {
				if (line.contains("VGA") || line.contains("3D controller") || line.contains("Display controller")) {
					int idx = line.indexOf(": ");
					names.add(idx >= 0 ? line.substring(idx + 2) : line);
				}
			}
		}
		//NVIDIA cards from nvidia-smi have the cleanest names.
		List<String> nvidia = runCommand("nvidia-smi", "--query-gpu=name", "--format=csv,noheader");
		for (String n : nvidia) {
			if (!n.isBlank() && !n.toLowerCase(Locale.ROOT).contains("failed")) {
				found.add(new GpuDevice(n));
			}
		}
		for (String n : names) {
			if (n.isBlank()) continue;
			GpuDevice gpu = new GpuDevice(n);
			//skip ones already listed by nvidia-smi
			if (gpu.vendor == GpuVendor.NVIDIA && found.stream().anyMatch(g -> g.vendor == GpuVendor.NVIDIA)) {
				continue;
			}
			//skip remote desktop / virtual display adapters
			String lower = n.toLowerCase(Locale.ROOT);
			if (lower.contains("basic display") || lower.contains("remote display") || lower.contains("virtual")) {
				continue;
			}
			found.add(gpu);
		}
		gpus = Collections.unmodifiableList(found);
		return gpus;
	}

	/**
	 * @return the first NVIDIA GPU or null if there is none.
	 */
	public static GpuDevice getNvidiaGPU() {
		for (GpuDevice g : getGPUs()) {
			if (g.vendor == GpuVendor.NVIDIA) return g;
		}
		return null;
	}

	/**
	 * @return the PYTORCH_FLAVOR override set by the user, or null.
	 */
	public static String getFlavorOverride() {
		return getEnvOrProperty(PYTORCH_FLAVOR);
	}

	/**
	 * The build of the PyTorch native library DJL would pick, or did pick if the
	 * engine is loaded, e.g. "cpu" or "cu128".
	 *
	 * @return the build flavour.
	 */
	public static String getLoadedFlavor() {
		if (engine != null) {
			try {
				//the library folder is named <version>-<flavor>-<os>, e.g. 2.7.1-cu128-win-x86_64
				String dir = Paths.get(ai.djl.pytorch.jni.LibUtils.getLibtorchPath()).getFileName().toString();
				Matcher m = Pattern.compile("-(cpu|cu\\d{3}|mkl)(-precxx11)?-").matcher(dir);
				if (m.find()) {
					return m.group(1);
				}
			}
			catch (Throwable e) {
				//fall through
			}
			return engine.getGpuCount() > 0 ? "cuda" : "cpu";
		}
		String override = getFlavorOverride();
		if (override != null) return override;
		String cuda = getCudaRuntimeVersion();
		return cuda == null ? "cpu" : "CUDA (" + cuda + " detected)";
	}

	/**
	 * Load (or get the already loaded) PyTorch engine. If DJL picked a CUDA build
	 * and it fails to load, the CPU build is tried instead (unless the user forced
	 * a build with PYTORCH_FLAVOR), since otherwise the model could not run at all,
	 * not even on the CPU.
	 *
	 * @param logPrefix - prefix for log messages, e.g. "SamWhistleMask".
	 * @return the engine or null if PyTorch could not be loaded.
	 */
	public static synchronized Engine getPyTorchEngine(String logPrefix) {
		if (engine != null) {
			return engine;
		}
		try {
			engine = Engine.getEngine(PYTORCH_ENGINE);
			engineError = null;
			return engine;
		}
		catch (Throwable e) {
			engineError = e;
			System.err.println(logPrefix + ": could not load the PyTorch " + getPyTorchVersion()
					+ " native library (" + describeError(e) + ")");
		}

		//try the CPU build if DJL picked a CUDA one and the user did not force it.
		if (getFlavorOverride() == null && getCudaRuntimeVersion() != null) {
			failedFlavor = "CUDA";
			System.err.println(logPrefix + ": the CUDA build of PyTorch could not be loaded - retrying with the CPU build. "
					+ "Set the environment variable " + PYTORCH_FLAVOR + "=cpu to always use the CPU build.");
			System.setProperty(PYTORCH_FLAVOR, "cpu");
			try {
				engine = Engine.getEngine(PYTORCH_ENGINE);
				engineError = null;
				fellBackToCPU = true;
				return engine;
			}
			catch (Throwable e) {
				engineError = e;
				System.err.println(logPrefix + ": the CPU build of PyTorch could not be loaded either ("
						+ describeError(e) + ")");
			}
		}
		printLoadAdvice(logPrefix);
		return null;
	}

	/**
	 * @return the error which stopped PyTorch loading, or null.
	 */
	public static Throwable getEngineError() {
		return engineError;
	}

	/**
	 * @return true if the CUDA build failed to load and the CPU build is used instead.
	 */
	public static boolean isCPUFallback() {
		return fellBackToCPU;
	}

	/**
	 * Print advice after PyTorch failed to load altogether.
	 */
	private static void printLoadAdvice(String logPrefix) {
		System.err.println(logPrefix + ": PyTorch is downloaded from https://publish.djl.ai the first time it is used, "
				+ "so the first run needs internet access. A partial download can be fixed by deleting the folder "
				+ Paths.get(System.getProperty("user.home"), ".djl.ai", "pytorch") + " and restarting PAMGuard.");
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		if (os.contains("win")) {
			System.err.println(logPrefix + ": on Windows PyTorch also needs the Microsoft Visual C++ Redistributable "
					+ "(x64) to be installed.");
		}
		System.err.println(logPrefix + ": to force the CPU build set the environment variable " + PYTORCH_FLAVOR
				+ "=cpu and restart PAMGuard.");
	}

	/**
	 * Messages about the GPU which explain which device the model will use and,
	 * if it is not the GPU, why not and what to do about it. Call after
	 * {@link #getPyTorchEngine(String)}.
	 *
	 * @param logPrefix - prefix for each message.
	 * @return list of messages.
	 */
	public static List<String> getGPUMessages(String logPrefix) {
		List<String> msgs = new ArrayList<>();
		String torch = getPyTorchVersion();
		String cudaNeed = getRequiredCudaVersion(torch);
		String cudaNeedS = cudaNeed == null ? "a CUDA version" : "CUDA " + cudaNeed + " or newer";
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		boolean mac = os.contains("mac");
		boolean torchGPU = engine != null && engine.getGpuCount() > 0;

		msgs.add(logPrefix + ": PyTorch " + torch + " (DJL " + getDJLVersion() + "), native library build: "
				+ (engine == null ? "not loaded" : getLoadedFlavor()));

		List<GpuDevice> gpuList = getGPUs();
		GpuDevice nvidia = getNvidiaGPU();

		if (mac) {
			String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
			if (arch.contains("aarch64") || arch.contains("arm")) {
				msgs.add(logPrefix + ": Apple Silicon GPU - the model will try the Metal (MPS) GPU with CPU fallback.");
			}
			else {
				msgs.add(logPrefix + ": Intel Mac - CPU only.");
			}
			return msgs;
		}

		if (nvidia != null) {
			String cudaRt = getCudaRuntimeVersion();
			String driverCuda = getDriverCudaVersion();
			if (torchGPU) {
				msgs.add(logPrefix + ": " + nvidia + " GPU detected - CUDA " + cudaRt + " found, using the GPU.");
			}
			else if (fellBackToCPU) {
				msgs.add(logPrefix + ": " + nvidia + " GPU detected - CUDA " + cudaRt + " found but the CUDA build "
						+ "of PyTorch " + torch + " could not be loaded. CPU fallback.");
			}
			else if (cudaRt == null) {
				msgs.add(logPrefix + ": " + nvidia + " GPU detected - CUDA library not found. CPU fallback. "
						+ "Install " + cudaNeedS + " (compatible with PyTorch " + torch + ") to use the GPU, "
						+ "and make sure its bin folder is on the PATH (or CUDA_PATH is set). "
						+ "CUDA is generally backwards compatible, so a more recent CUDA will usually work. "
						+ "Run nvidia-smi from a command prompt to see the most recent CUDA version your driver supports"
						+ (driverCuda == null ? "." : " (here CUDA " + driverCuda + ")."));
			}
			else if (cudaNeed != null && compareVersions(cudaRt, cudaNeed) < 0) {
				msgs.add(logPrefix + ": " + nvidia + " GPU detected - CUDA " + cudaRt + " found but PyTorch " + torch
						+ " needs " + cudaNeedS + ". CPU fallback. Install a newer CUDA to use the GPU"
						+ (driverCuda == null ? "." : " (your driver supports up to CUDA " + driverCuda + ")."));
			}
			else if (getFlavorOverride() != null && getFlavorOverride().startsWith("cpu")) {
				msgs.add(logPrefix + ": " + nvidia + " GPU detected - " + PYTORCH_FLAVOR + "=" + getFlavorOverride()
						+ " forces the CPU build of PyTorch. CPU fallback.");
			}
			else {
				msgs.add(logPrefix + ": " + nvidia + " GPU detected - CUDA " + cudaRt
						+ " found but PyTorch cannot see the GPU. CPU fallback.");
			}
			if (driverCuda != null && cudaNeed != null && compareVersions(driverCuda, cudaNeed) < 0) {
				msgs.add(logPrefix + ": the NVIDIA driver only supports up to CUDA " + driverCuda
						+ " - update the driver to use the GPU with PyTorch " + torch + ".");
			}
			return msgs;
		}

		if (!gpuList.isEmpty()) {
			GpuDevice g = gpuList.get(0);
			msgs.add(logPrefix + ": " + g + " GPU detected - CPU fallback. PAMGuard deep learning modules only "
					+ "support NVIDIA GPUs (CUDA) on " + (os.contains("win") ? "Windows" : "Linux") + ".");
			return msgs;
		}

		msgs.add(logPrefix + ": no GPU detected - CPU fallback.");
		return msgs;
	}

	/**
	 * Multi-line summary of the PyTorch and GPU setup, for a tooltip.
	 *
	 * @return the summary text.
	 */
	public static String getSummary() {
		StringBuilder sb = new StringBuilder();
		String torch = getPyTorchVersion();
		String cudaNeed = getRequiredCudaVersion(torch);
		sb.append("PyTorch: ").append(torch).append(" (Deep Java Library ").append(getDJLVersion()).append(")\n");
		sb.append("Compatible CUDA: ").append(cudaNeed == null ? "unknown" : cudaNeed + " or newer").append("\n");
		String cudaRt = getCudaRuntimeVersion();
		sb.append("Installed CUDA toolkit: ").append(cudaRt == null ? "not found" : cudaRt).append("\n");

		List<GpuDevice> gpuList = getGPUs();
		if (gpuList.isEmpty()) {
			sb.append("GPU: none detected\n");
		}
		else {
			for (GpuDevice g : gpuList) {
				sb.append("GPU: ").append(g.name).append("\n");
			}
		}
		if (getNvidiaGPU() != null) {
			String driver = getNvidiaDriverVersion();
			String driverCuda = getDriverCudaVersion();
			sb.append("NVIDIA driver: ").append(driver == null ? "unknown" : driver);
			if (driverCuda != null) {
				sb.append(" (supports CUDA up to ").append(driverCuda).append(")");
			}
			sb.append("\n");
		}
		if (getFlavorOverride() != null) {
			sb.append(PYTORCH_FLAVOR).append(": ").append(getFlavorOverride()).append("\n");
		}
		if (engine != null) {
			sb.append("PyTorch build loaded: ").append(getLoadedFlavor());
			if (isAppleSilicon()) {
				sb.append(" (includes Apple GPU / MPS support)");
			}
			if (fellBackToCPU) {
				sb.append(" (CUDA build failed to load)");
			}
			sb.append("\n");
		}
		else if (engineError != null) {
			sb.append("PyTorch failed to load: ").append(describeError(engineError)).append("\n");
		}
		sb.append("Expected device: ").append(expectedDevice());
		return sb.toString();
	}

	/**
	 * @return true if running on an Apple Silicon Mac.
	 */
	private static boolean isAppleSilicon() {
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
		return os.contains("mac") && (arch.contains("aarch64") || arch.contains("arm"));
	}

	/**
	 * @return a short description of the device the model is expected to run on.
	 */
	private static String expectedDevice() {
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
		if (os.contains("mac")) {
			return (arch.contains("aarch64") || arch.contains("arm")) ? "Apple GPU (MPS), CPU fallback" : "CPU";
		}
		if (engine != null) {
			return engine.getGpuCount() > 0 ? "NVIDIA GPU (CUDA), CPU fallback" : "CPU";
		}
		if (getNvidiaGPU() != null && getCudaRuntimeVersion() != null
				&& (getFlavorOverride() == null || !getFlavorOverride().startsWith("cpu"))) {
			return "NVIDIA GPU (CUDA), CPU fallback";
		}
		return "CPU";
	}

	/**
	 * Describe an error including its root cause, which for native library
	 * problems is usually the useful part (e.g. which DLL could not be loaded).
	 *
	 * @param e - the error.
	 * @return the description.
	 */
	public static String describeError(Throwable e) {
		StringBuilder sb = new StringBuilder(String.valueOf(e.getMessage()));
		Throwable cause = e.getCause();
		int n = 0;
		while (cause != null && cause != e && n++ < 5) {
			sb.append(" <- ").append(cause.getClass().getSimpleName()).append(": ").append(cause.getMessage());
			e = cause;
			cause = cause.getCause();
		}
		return sb.toString();
	}

	private static GpuVendor vendorOf(String name) {
		String n = name.toLowerCase(Locale.ROOT);
		if (n.contains("nvidia") || n.contains("geforce") || n.contains("quadro") || n.contains("tesla")) return GpuVendor.NVIDIA;
		if (n.contains("amd") || n.contains("radeon") || n.contains("ati ")) return GpuVendor.AMD;
		if (n.contains("intel")) return GpuVendor.INTEL;
		if (n.contains("apple")) return GpuVendor.APPLE;
		return GpuVendor.OTHER;
	}

	private static void runNvidiaSmi() {
		if (nvidiaSmiRun) return;
		nvidiaSmiRun = true;
		Pattern cudaP = Pattern.compile("CUDA (?:UMD |Driver )?Version:\\s*([\\d.]+)");
		Pattern driverP = Pattern.compile("Driver Version:\\s*([\\d.]+)");
		for (String line : runCommand("nvidia-smi")) {
			Matcher m = cudaP.matcher(line);
			if (m.find() && nvidiaSmiCuda == null) nvidiaSmiCuda = m.group(1);
			m = driverP.matcher(line);
			if (m.find() && nvidiaDriver == null) nvidiaDriver = m.group(1);
		}
	}

	/**
	 * Run a command and return its output lines. Returns an empty list if the
	 * command does not exist, fails or takes more than a few seconds.
	 */
	private static List<String> runCommand(String... cmd) {
		List<String> lines = new ArrayList<>();
		Process p = null;
		try {
			ProcessBuilder pb = new ProcessBuilder(cmd);
			pb.redirectErrorStream(true);
			p = pb.start();
			try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
				String line;
				while ((line = r.readLine()) != null) {
					lines.add(line);
				}
			}
			if (!p.waitFor(5, TimeUnit.SECONDS)) {
				p.destroyForcibly();
				return new ArrayList<>();
			}
			if (p.exitValue() != 0) {
				return new ArrayList<>();
			}
		}
		catch (Exception e) {
			if (p != null) p.destroyForcibly();
			return new ArrayList<>();
		}
		return lines;
	}

	private static String getEngineProperty(String key, String def) {
		try (InputStream is = ai.djl.pytorch.engine.PtEngine.class.getClassLoader()
				.getResourceAsStream("pytorch-engine.properties")) {
			if (is == null) return def;
			Properties prop = new Properties();
			prop.load(is);
			return prop.getProperty(key, def);
		}
		catch (Throwable e) {
			return def;
		}
	}

	private static String getEnvOrProperty(String key) {
		String v = System.getProperty(key);
		if (v == null || v.isEmpty()) {
			v = System.getenv(key);
		}
		return (v == null || v.isEmpty()) ? null : v;
	}

	/**
	 * Compare two dotted version strings numerically.
	 */
	static int compareVersions(String a, String b) {
		String[] pa = a.split("\\.");
		String[] pb = b.split("\\.");
		for (int i = 0; i < Math.max(pa.length, pb.length); i++) {
			int x = i < pa.length ? parse(pa[i]) : 0;
			int y = i < pb.length ? parse(pb[i]) : 0;
			if (x != y) return Integer.compare(x, y);
		}
		return 0;
	}

	private static int parse(String s) {
		try {
			return Integer.parseInt(s.replaceAll("\\D", ""));
		}
		catch (NumberFormatException e) {
			return 0;
		}
	}
}
