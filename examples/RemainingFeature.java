package examples;

import com.shwan.quotaglass.FeatureModule;
import com.shwan.quotaglass.FeatureUi;

/** Buildable source example, deliberately not registered in the shipped product. */
public final class RemainingFeature implements FeatureModule {
    public String id() { return "example.remaining"; }
    public int route() { return 1000; }
    public String title() { return "Quota snapshot"; }
    public Placement placement() { return Placement.DISPLAY; }
    public void settings(FeatureUi ui) {
        ui.heading("Quota snapshot");
        ui.quota("example.remaining");
        ui.action("Refresh quota", ui::refreshQuota);
        ui.value("Current query state", () -> ui.snapshot().error.name());
        ui.value("Revision", () -> Long.toString(ui.revision().version));
    }
}
