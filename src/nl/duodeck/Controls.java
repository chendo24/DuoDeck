package nl.duodeck;
import android.hardware.input.InputManager;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/**
 * Input capability, dynamic Retro/Xbox button layout detection, and display routing.
 * Supports automatic detection via connected InputDevice vendor/name (e.g. Retroid Retro vs Xbox
 * controller style) plus manual override in Instellingen > Beeld en bediening.
 */
final class Controls implements InputManager.InputDeviceListener {
    static final int LAYOUT_AUTO = 0, LAYOUT_RETRO = 1, LAYOUT_XBOX = 2;
    private static final int VENDOR_MICROSOFT = 0x045e, VENDOR_NINTENDO = 0x057e;

    final Main m;
    InputManager manager;
    boolean pad, keys, detectedXbox;

    Controls(Main owner) {
        m = owner;
    }

    void start() {
        manager = m.getSystemService(InputManager.class);
        manager.registerInputDeviceListener(this, m.ui);
        detect();
    }

    void stop() {
        if (manager != null)
            manager.unregisterInputDeviceListener(this);
        manager = null;
    }

    static boolean compatible(int sources, boolean virtual, boolean enabled, boolean faceKeys) {
        return !virtual && enabled && ((sources & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                || (sources & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                || faceKeys && (sources & InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD);
    }

    /** Classifies a hardware gamepad descriptor as Xbox-style vs Retro/Nintendo-style. */
    static boolean isXboxDescriptor(String name, int vendorId) {
        if (vendorId == VENDOR_MICROSOFT)
            return true;
        if (vendorId == VENDOR_NINTENDO)
            return false;
        String low = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (low.contains("nintendo") || low.contains("switch") || low.contains("joy-con")
                || low.contains("retroid") || low.contains("retro"))
            return false;
        return low.contains("xbox") || low.contains("x-box") || low.contains("xinput")
                || low.contains("microsoft") || low.contains("360 controller");
    }

    int layoutMode() {
        int v = m.prefs == null ? LAYOUT_AUTO : m.prefs.getInt("controllerLayout", LAYOUT_AUTO);
        return v >= LAYOUT_AUTO && v <= LAYOUT_XBOX ? v : LAYOUT_AUTO;
    }

    void setLayoutMode(int mode) {
        int clamped = Math.max(LAYOUT_AUTO, Math.min(LAYOUT_XBOX, mode));
        m.prefs.edit().putInt("controllerLayout", clamped).apply();
        notifyLayoutChanged();
    }

    boolean xboxLayout() {
        int mode = layoutMode();
        if (mode == LAYOUT_RETRO)
            return false;
        if (mode == LAYOUT_XBOX)
            return true;
        return detectedXbox;
    }

    String layoutSummary() {
        int mode = layoutMode();
        if (mode == LAYOUT_RETRO)
            return "Retro (Y = favoriet)";
        if (mode == LAYOUT_XBOX)
            return "Xbox (X = favoriet)";
        return detectedXbox ? "Automatisch · Xbox (X)" : "Automatisch · Retro (Y)";
    }

    /** Dynamic keycode & printed label for the left face button (Favorite / Backspace shortcut). */
    int favKeyCode() {
        return xboxLayout() ? KeyEvent.KEYCODE_BUTTON_X : KeyEvent.KEYCODE_BUTTON_Y;
    }

    String favLabel() {
        return xboxLayout() ? "X" : "Y";
    }

    boolean isFavKey(int keyCode) {
        return keyCode == favKeyCode();
    }

    /** Dynamic keycode & printed label for the top face button (Screenshot lightbox shortcut). */
    int mediaKeyCode() {
        return xboxLayout() ? KeyEvent.KEYCODE_BUTTON_Y : KeyEvent.KEYCODE_BUTTON_X;
    }

    String mediaLabel() {
        return xboxLayout() ? "Y" : "X";
    }

    boolean isMediaKey(int keyCode) {
        return keyCode == mediaKeyCode();
    }

    boolean present() {
        boolean found = false;
        boolean xbox = false;
        for (int id : manager.getInputDeviceIds()) {
            InputDevice device = manager.getInputDevice(id);
            if (device == null || !device.isEnabled() || device.isVirtual())
                continue;
            boolean buttons = false;
            if (device.supportsSource(InputDevice.SOURCE_DPAD)) {
                boolean[] face = device.hasKeys(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B);
                buttons = face[0] && face[1];
            }
            if (compatible(device.getSources(), false, true, buttons)) {
                found = true;
                if (isXboxDescriptor(device.getName(), device.getVendorId()))
                    xbox = true;
            }
        }
        detectedXbox = xbox;
        return found;
    }

    public void onInputDeviceAdded(int id) {
        detect();
    }

    public void onInputDeviceChanged(int id) {
        detect();
    }

    public void onInputDeviceRemoved(int id) {
        detect();
    }

    private void notifyLayoutChanged() {
        if (m.primary != null)
            m.primary.status();
        if (m.second != null) {
            if (m.second.getChildAt(0) instanceof Remote)
                ((Remote) m.second.getChildAt(0)).profile();
            m.second.status();
        }
        SoloPage page = SoloPage.get(m.current);
        if (page != null)
            page.profile();
        if (m.gameInfoMgr != null && m.gameInfoMgr.visible())
            m.gameInfoMgr.refreshControls();
        m.invalidateTop(false);
    }

    void detect() {
        if (manager == null || !m.started)
            return;
        boolean prevXbox = detectedXbox;
        boolean connected = present();
        if (pad == connected) {
            if (prevXbox != detectedXbox)
                notifyLayoutChanged();
            return;
        }
        if (!m.dual() && m.primary.solo.phone != null)
            m.primary.solo.phone.remember();
        pad = connected;
        keys = false;
        if (!pad) {
            m.focus = -1;
            m.topFocus = -1;
        }
        m.primary.rebuild();
        if (m.second != null)
            m.second.rebuild();
        SoloPage page = SoloPage.get(m.current);
        if (page != null)
            page.profile();
        if (m.gameInfoMgr != null && m.gameInfoMgr.visible())
            m.gameInfoMgr.refreshControls();
        if (m.second != null && m.second.getChildAt(0) instanceof Remote)
            ((Remote) m.second.getChildAt(0)).profile();
        if (m.current != null && m.current.getListView() != null && pad) {
            ListView list = m.current.getListView();
            if (!list.hasFocus() || list.getSelectedItemPosition() < 0) {
                int at = m.option;
                if (at < list.getFirstVisiblePosition() || at > list.getLastVisiblePosition())
                    at = list.getFirstVisiblePosition();
                while (at >= 0 && at < list.getCount() && !list.getAdapter().isEnabled(at)) at++;
                if (at >= 0 && at < list.getCount())
                    Sheets.selectRow(list, at);
            }
        }
        m.primary.status();
        if (m.second != null)
            m.second.status();
    }

    void key(KeyEvent event) {
        int code = event.getKeyCode();
        if (event.getAction() == KeyEvent.ACTION_DOWN && !pad && !keys
                && (code >= KeyEvent.KEYCODE_DPAD_UP && code <= KeyEvent.KEYCODE_DPAD_CENTER
                        || KeyEvent.isGamepadButton(code) || code == KeyEvent.KEYCODE_ENTER)) {
            keys = true;
            DeckView sh = m.shelf();
            if (sh != null)
                sh.invalidate();
        }
    }

    void touch() {
        if (keys && !pad) {
            keys = false;
            m.topFocus = -1;
            DeckView sh = m.shelf();
            if (sh != null) {
                sh.invalidate();
                if (sh.listShelf != null)
                    sh.listShelf.redraw();
                if (sh.solo != null && sh.solo.phone != null)
                    sh.solo.phone.redraw();
            }
        }
    }
}
