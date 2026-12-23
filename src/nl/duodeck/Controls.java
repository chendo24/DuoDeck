package nl.duodeck;
import android.hardware.input.InputManager;
import android.view.*;
import android.widget.*;

/** Input capability and display routing are independent. Never identify a gamepad by model or name. */
final class Controls implements InputManager.InputDeviceListener {
    final Main m;
    InputManager manager;
    boolean pad, keys;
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
    boolean present() {
        for (int id : manager.getInputDeviceIds()) {
            InputDevice device = manager.getInputDevice(id);
            if (device == null || !device.isEnabled() || device.isVirtual())
                continue;
            boolean buttons = false;
            if (device.supportsSource(InputDevice.SOURCE_DPAD)) {
                boolean[] face = device.hasKeys(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B);
                buttons = face[0] && face[1];
            }
            if (compatible(device.getSources(), false, true, buttons))
                return true;
        }
        return false;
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
    void detect() {
        if (manager == null || !m.started)
            return;
        boolean connected = present();
        if (pad == connected)
            return;
        if (!m.dual() && m.primary.solo.phone != null)
            m.primary.solo.phone.remember();
        pad = connected;
        keys = false;
        if (!pad)
            m.focus = -1;
        m.primary.rebuild();
        if (m.second != null)
            m.second.rebuild();
        SoloPage page = SoloPage.get(m.current);
        if (page != null)
            page.profile();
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
            m.shelf().invalidate();
        }
    }
    void touch() {
        if (keys && !pad) {
            keys = false;
            m.shelf().invalidate();
        }
    }
}
