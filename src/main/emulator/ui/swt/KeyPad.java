package emulator.ui.swt;

import emulator.Emulator;
import emulator.KeyMapping;
import emulator.UILocale;
import org.eclipse.swt.SWT;
import org.eclipse.swt.events.ControlEvent;
import org.eclipse.swt.events.ControlListener;
import org.eclipse.swt.events.DisposeEvent;
import org.eclipse.swt.events.DisposeListener;
import org.eclipse.swt.events.MouseAdapter;
import org.eclipse.swt.events.MouseEvent;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;

public final class KeyPad implements ControlListener, DisposeListener {
	// Indices into KeyMapping.deviceKeycodes; digits use their numeric value.
	private static final int KEY_STAR = 10;
	private static final int KEY_POUND = 11;
	private static final int KEY_UP = 12;
	private static final int KEY_DOWN = 13;
	private static final int KEY_LEFT = 14;
	private static final int KEY_RIGHT = 15;
	private static final int KEY_CENTER = 16;
	private static final int KEY_LEFT_SOFT = 17;
	private static final int KEY_RIGHT_SOFT = 18;

	private static final int FLAT_BUTTON = SWT.FLAT | SWT.PUSH;

	// Layout metrics (all columns line up; soft keys and number keys are the same width).
	private static final int CONTENT_WIDTH = 276;
	private static final int SOFT_KEY_WIDTH = (CONTENT_WIDTH - 8) / 2;
	private static final int NUMBER_KEY_WIDTH = (CONTENT_WIDTH - 12) / 3;
	private static final int PAD_KEY_WIDTH = 64;

	private Shell shell;
	private Shell ownerShell;
	private boolean open;

	private void createContents() {
		shell = new Shell(SWT.TITLE | SWT.CLOSE | SWT.MIN);
		shell.setText(UILocale.get("KEYPAD_FRAME_TITLE", "Keypad"));
		shell.setImage(new Image(Display.getCurrent(), getClass().getResourceAsStream("/res/icon")));

		GridLayout layout = new GridLayout(1, false);
		layout.marginWidth = 12;
		layout.marginHeight = 12;
		layout.verticalSpacing = 10;
		layout.horizontalSpacing = 0;
		shell.setLayout(layout);

		createSoftKeys();
		createNavigationPad();
		createNumberPad();

		shell.pack();
	}

	private void createSoftKeys() {
		Composite row = new Composite(shell, SWT.NONE);
		GridLayout layout = new GridLayout(2, true);
		layout.marginWidth = 0;
		layout.marginHeight = 0;
		layout.horizontalSpacing = 8;
		layout.verticalSpacing = 0;
		row.setLayout(layout);
		row.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));

		createKey(row, UILocale.get("KEYPAD_FRAME_LSK", "Left Soft Key"), KEY_LEFT_SOFT, FLAT_BUTTON,
				keyData(SOFT_KEY_WIDTH, 34));
		createKey(row, UILocale.get("KEYPAD_FRAME_RSK", "Right Soft Key"), KEY_RIGHT_SOFT, FLAT_BUTTON,
				keyData(SOFT_KEY_WIDTH, 34));
	}

	private void createNavigationPad() {
		Composite pad = new Composite(shell, SWT.NONE);
		GridLayout layout = new GridLayout(3, true);
		layout.marginWidth = 0;
		layout.marginHeight = 0;
		layout.horizontalSpacing = 4;
		layout.verticalSpacing = 4;
		pad.setLayout(layout);
		pad.setLayoutData(new GridData(GridData.HORIZONTAL_ALIGN_CENTER));

		// Row 1: empty, Up, empty
		createPadSpacer(pad);
		createKey(pad, "\u25B2", KEY_UP, FLAT_BUTTON, keyData(PAD_KEY_WIDTH, 34));
		createPadSpacer(pad);

		// Row 2: Left, OK, Right
		createKey(pad, "\u25C0", KEY_LEFT, FLAT_BUTTON, keyData(PAD_KEY_WIDTH, 40));
		createKey(pad, UILocale.get("KEYPAD_FRAME_CENTER", "OK"), KEY_CENTER, FLAT_BUTTON,
				keyData(PAD_KEY_WIDTH, 40)).setFocus();
		createKey(pad, "\u25B6", KEY_RIGHT, FLAT_BUTTON, keyData(PAD_KEY_WIDTH, 40));

		// Row 3: empty, Down, empty
		createPadSpacer(pad);
		createKey(pad, "\u25BC", KEY_DOWN, FLAT_BUTTON, keyData(PAD_KEY_WIDTH, 34));
		createPadSpacer(pad);
	}

	private void createNumberPad() {
		Composite grid = new Composite(shell, SWT.NONE);
		GridLayout layout = new GridLayout(3, true);
		layout.marginWidth = 0;
		layout.marginHeight = 0;
		layout.horizontalSpacing = 6;
		layout.verticalSpacing = 6;
		grid.setLayout(layout);
		grid.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));

		String[] digitLabels = {"0", "1", "2 abc", "3 def", "4 ghi", "5 jkl", "6 mno", "7 pqrs", "8 tuv", "9 wxyz"};
		for (int digit = 1; digit <= 9; digit++) {
			createKey(grid, digitLabels[digit], digit, FLAT_BUTTON, keyData(NUMBER_KEY_WIDTH, 34));
		}
		createKey(grid, "* .", KEY_STAR, FLAT_BUTTON, keyData(NUMBER_KEY_WIDTH, 34));
		createKey(grid, digitLabels[0], 0, FLAT_BUTTON, keyData(NUMBER_KEY_WIDTH, 34));
		createKey(grid, "# -+", KEY_POUND, FLAT_BUTTON, keyData(NUMBER_KEY_WIDTH, 34));
	}

	private static GridData keyData(int width, int height) {
		GridData data = new GridData(GridData.FILL_BOTH);
		data.widthHint = width;
		data.heightHint = height;
		return data;
	}

	private static void createPadSpacer(Composite parent) {
		Label spacer = new Label(parent, SWT.NONE);
		GridData data = new GridData();
		data.widthHint = PAD_KEY_WIDTH;
		data.heightHint = 34;
		spacer.setLayoutData(data);
	}

	private Button createKey(Composite parent, String label, int keyIndex, int style, GridData layout) {
		Button button = new Button(parent, style);
		button.setText(label);
		if (layout != null) {
			button.setLayoutData(layout);
		}
		button.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseDown(MouseEvent event) {
				dispatchKey(keyIndex, true);
			}

			@Override
			public void mouseUp(MouseEvent event) {
				dispatchKey(keyIndex, false);
			}
		});
		return button;
	}

	private static void dispatchKey(int keyIndex, boolean pressed) {
		try {
			EmulatorScreen screen = (EmulatorScreen) Emulator.getEmulator().getScreen();
			int keyCode = Integer.parseInt(KeyMapping.deviceKeycodes[keyIndex]);
			if (pressed) {
				screen.handleKeyPress(keyCode);
			} else {
				screen.handleKeyRelease(keyCode);
			}
		} catch (Exception ignored) {}
	}

	public Shell getShell() {
		return shell;
	}

	public boolean isOpen() {
		return open;
	}

	public void open(Shell ownerShell) {
		createContents();
		Display display = Display.getCurrent();
		this.ownerShell = ownerShell;
		shell.setLocation(getDockLocation());
		open = true;
		shell.open();
		shell.addControlListener(this);
		shell.addDisposeListener(this);
		while (!shell.isDisposed()) {
			if (!display.readAndDispatch()) {
				display.sleep();
			}
		}
		open = false;
	}

	public void dispose() {
		if (shell != null && !shell.isDisposed()) {
			shell.dispose();
		}
		open = false;
	}

	private Point getDockLocation() {
		Point ownerLocation = ownerShell.getLocation();
		return new Point(ownerLocation.x + ownerShell.getSize().x, ownerLocation.y);
	}

	@Override
	public void controlMoved(ControlEvent event) {
		Point dockLocation = getDockLocation();
		Point keypadLocation = shell.getLocation();
		if (Math.abs(dockLocation.x - keypadLocation.x) < 10 && Math.abs(dockLocation.y - keypadLocation.y) < 20) {
			shell.setLocation(dockLocation);
		}
	}

	@Override
	public void controlResized(ControlEvent event) {
	}

	@Override
	public void widgetDisposed(DisposeEvent event) {
		dispose();
	}
}
