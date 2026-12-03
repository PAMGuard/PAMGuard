package rawDeepLearningClassifier.layoutFX;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.util.Duration;
import pamViewFX.PamGuiManagerFX;
import pamViewFX.fxGlyphs.PamGlyphDude;
import pamViewFX.fxNodes.PamButton;
import pamViewFX.fxNodes.PamVBox;
import pamViewFX.fxNodes.popOver.PamPopOver;
import rawDeepLearningClassifier.TorchGpuInfo;

/**
 * A small "chip" button shared by the deep learning modules (the deep learning
 * classifier and Deep Whistle) which shows the compute device setup: the bundled
 * PyTorch version, the compatible CUDA version, the installed CUDA toolkit, the
 * GPUs found and the device models are expected to run on.
 * <p>
 * Hovering shows the summary in a tooltip; clicking opens it in a pop over where
 * it can be copied, with advice on using a GPU. The summary is worked out on a
 * background thread (it runs external commands such as nvidia-smi) each time it
 * is shown, so it reflects the engine once a model has been loaded.
 *
 * @author Jamie Macaulay
 */
public class DLDeviceButton extends PamButton {

	private static final String TITLE = "Deep learning compute device";

	private static final String CHECKING = "Checking PyTorch, CUDA and GPU...";

	private static final String ADVICE = "Only NVIDIA GPUs are supported on Windows and Linux. To use one, "
			+ "install a CUDA toolkit at least as new as the compatible CUDA version and make sure its bin "
			+ "folder is on the PATH. Run nvidia-smi to see the newest CUDA version your driver supports. "
			+ "Set the environment variable PYTORCH_FLAVOR=cpu to always use the CPU. "
			+ "On Apple Silicon Macs PyTorch models run on the Apple GPU (MPS).";

	private final Tooltip tooltip;

	/**
	 * The last summary worked out, shown straight away while it is refreshed.
	 */
	private volatile String lastSummary = null;

	public DLDeviceButton() {
		super();
		setGraphic(PamGlyphDude.createPamIcon("mdi2c-chip", PamGuiManagerFX.iconSize));
		getStyleClass().add("icon-button"); //keeps the button small

		//use the tooltip's own text so the theme's tooltip colours apply.
		tooltip = new Tooltip(TITLE + "\n" + CHECKING);
		tooltip.setShowDuration(Duration.seconds(60));
		tooltip.setShowDelay(Duration.millis(300));
		tooltip.setOnShowing(e -> refresh(text -> tooltip.setText(TITLE + "\n" + text)));
		setTooltip(tooltip);

		setOnAction(e -> showPopOver());

		//work out the summary once up front so the first hover is quick.
		refresh(text -> tooltip.setText(TITLE + "\n" + text));
	}

	/**
	 * Interface to receive the summary text on the FX thread.
	 */
	private interface SummaryConsumer {
		void accept(String text);
	}

	/**
	 * Work out the summary on a background thread and pass it to the consumer on
	 * the FX thread.
	 */
	private void refresh(SummaryConsumer consumer) {
		Thread t = new Thread(() -> {
			String summary;
			try {
				summary = TorchGpuInfo.getSummary();
			}
			catch (Throwable ex) {
				summary = "Could not read the PyTorch / GPU information: " + ex.getMessage();
			}
			lastSummary = summary;
			final String s = summary;
			Platform.runLater(() -> consumer.accept(s));
		}, "Deep learning device check");
		t.setDaemon(true);
		t.start();
	}

	/**
	 * Show the summary in a pop over so it can be read and copied.
	 */
	private void showPopOver() {
		PamVBox content = new PamVBox();
		content.setSpacing(8);
		content.setPadding(new Insets(10));
		content.setMaxWidth(440);

		Label title = new Label(TITLE);
		PamGuiManagerFX.titleFont2style(title);

		TextArea text = new TextArea(lastSummary == null ? CHECKING : lastSummary);
		text.setEditable(false);
		text.setWrapText(true);
		text.setPrefRowCount(9);
		text.setPrefColumnCount(42);

		Label advice = new Label(ADVICE);
		advice.setWrapText(true);
		advice.setMaxWidth(420);

		content.getChildren().addAll(title, text, advice);

		refresh(s -> text.setText(s));

		PamPopOver popOver = new PamPopOver(content);
		popOver.setResizeAbility(false);
		popOver.setDetachable(false);
		//the pop over window picks up the dialog's style sheets; the FlatLaf sheets
		//colour its body to match the light / dark scheme (see pamFlatLafLight.css).
		popOver.show(this);
	}
}
