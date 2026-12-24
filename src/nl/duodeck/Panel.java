package nl.duodeck;
import android.app.*;
import android.content.res.Configuration;
import android.os.*;
import android.view.*;

/** Fallback for built-in displays allowing activities but no Presentation windows. */
public final class Panel extends Activity {
    Main owner;
    DeckView deck;
    int target;
    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);
        target = getIntent().getIntExtra("screen", -1);
        owner = Main.live;
        if (!valid()) {
            finish();
            return;
        }
        Main.fullscreen(getWindow());
        deck = new DeckView(this, owner, true);
        setContentView(deck);
        if (Build.VERSION.SDK_INT >= 33)
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, () -> owner.back());
    }
    boolean valid() {
        return owner != null && Main.live == owner && getDisplay() != null
                && getDisplay().getDisplayId() == target && owner.screen == target;
    }
    @Override
    public void onResume() {
        super.onResume();
        if (valid())
            owner.attach(this);
        else
            finish();
    }
    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (!valid()) {
            finish();
            return;
        }
        Main.fullscreen(getWindow());
        if (deck != null)
            deck.invalidate();
    }
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (valid()) {
            if (owner.key(e))
                return true;
            if (owner.current != null && owner.current.isShowing())
                return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override
    public void onDestroy() {
        if (owner != null)
            owner.detach(this);
        super.onDestroy();
    }
}
