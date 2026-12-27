package nl.duodeck;

import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

/**
 * Refresh a failed, anonymous shelf once connectivity is back. Do not retry transfers, re-submit
 * a search, contact a personal collection or disturb an open sheet. No background network watcher.
 */
final class CatalogueNetwork {
    private final Main m;
    private ConnectivityManager manager;
    private boolean missed;
    private final Runnable recover = this::restore;
    private final ConnectivityManager.NetworkCallback listener = new ConnectivityManager.NetworkCallback() {
        @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
            if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
                schedule();
        }
    };

    CatalogueNetwork(Main owner) {
        m = owner;
    }

    boolean online() {
        try {
            ConnectivityManager cm = m.getSystemService(ConnectivityManager.class);
            return cm == null || cm.getActiveNetwork() != null;
        } catch (RuntimeException unavailable) {
            // A restricted Android build may not expose network state. The actual request is decisive.
            return true;
        }
    }

    private boolean validated() {
        if (manager == null)
            return false;
        try {
            NetworkCapabilities caps = manager.getNetworkCapabilities(manager.getActiveNetwork());
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    void start() {
        if (manager != null)
            return;
        try {
            manager = m.getSystemService(ConnectivityManager.class);
            if (manager != null)
                manager.registerDefaultNetworkCallback(listener, m.ui);
        } catch (RuntimeException unavailable) {
            manager = null;
        }
    }

    void stop() {
        if (manager != null) {
            try {
                manager.unregisterNetworkCallback(listener);
            } catch (RuntimeException ignored) {
                // Some vendor builds remove callbacks themselves on activity stop.
            }
            manager = null;
        }
        m.ui.removeCallbacks(recover);
    }

    void failed() {
        if (m.net.transport == Net.HTTPS && !online())
            missed = true;
    }

    void schedule() {
        if (!missed || !m.active || !m.started || m.pending != 0 || m.current != null)
            return;
        m.ui.removeCallbacks(recover);
        m.ui.postDelayed(recover, 650);
    }

    private void restore() {
        if (!missed || !m.active || !m.started || m != Main.live || m.isFinishing() || m.current != null
                || m.pending != 0 || m.blueLoadingMore || !validated() || !m.followsReady())
            return;
        missed = false;
        if (!m.query.isEmpty() || m.libraryEnabled() || m.errors.keySet().stream().noneMatch(Offline::allowed))
            return;
        for (Catalog.Source s : m.sources)
            if (m.enabled(s) && !Offline.allowed(s.id))
                return;
        m.refreshCatalogues();
    }
}
