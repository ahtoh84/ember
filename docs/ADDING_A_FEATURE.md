# Adding an OPPO feature

1. Add an Android library under `features/<name>`, depending only on `:core`. Use a unique namespace and feature ID. Add it to settings and the app's dependencies.
2. Put read/detect/apply/verify/restore logic in a repository with injected RootExecutor and, when needed, AssetSource. Keep identifier validation at the public API boundary. Avoid Context dependencies in repositories so failure paths can be exercised on the JVM.
3. Put nontrivial privileged and boot logic in namespaced assets, with explicit device/firmware compatibility, ownership checks, narrow paths, locks, metadata validation and recovery. Never use an app-private setting as proof that a root write succeeded.
4. Expose a Feature implementation whose page uses FeatureHost for asynchronous work, confirmation and results. Constructing a page must not mutate the device. Use public repository APIs for shared app-specific controls.
   - Describe every fix with a `Fix` (problem in one line, the problem in detail, how Ember fixes it, caveats) and return it from `fixes()`. Pages show it with `Views.fixCard`, which the feature then fills with that fix's status and actions; dashboard controls attach it with `.fixes(...)`. Write for someone who has never seen the research: say what goes wrong, what changes on the device, and what has not been verified.
   - Build pages from `Views` (page, header, card, statusRow, pill, primary/tonal/danger buttons, callout, disclosure, output). Never hard-code colors: use the semantic `op_*` colors in `core/src/main/res/values[-night]/colors.xml`, which provide the dark default and the light theme.
   - Return the feature's prerequisites from `requirements()` (an installed module, an enabled hook) with a read-only check, why it's needed, directions and an official download link. They appear on the setup checklist; use `Requirement.module(...)` for KernelSU modules and return UNKNOWN rather than MISSING when a check can't decide.
   - Return a tintable 24 dp vector from `icon()` for the navigation rail/tabs. Confirmation buttons name the action ("Install", "Turn off"), not "OK".
5. Register one instance in FeatureRegistry. Navigation is automatic. Override Feature.dashboard(context, host) to return read-only DashboardControl snapshots and feature-owned change callbacks. Unknown is distinct from OFF; per-app features should return a link rather than a global switch. The host confirms changes and reloads state after completion. Do not add feature branches or root commands to MainActivity.
6. Add tests for the feature's meaningful failure boundaries and preservation behavior. Distinguish mocked recovery, actual device writes and actual hardware observations. Update verification/recovery docs.
7. Document permissions, restart requirements, ownership transfer and uninstall semantics. No runtime downloaded root scripts, telemetry or secrets.

Example shape:

```java
public final class ExampleFeature implements Feature {
  static final Fix FIX = new Fix("example.fix", "Example fix",
      "One line: what goes wrong for the user.",
      "What goes wrong, why, and when you notice it.",
      "What Ember changes on the device and how it stays safe.",
      "Costs, prerequisites and anything not yet verified.");
  public String id() { return "example"; }
  public String title() { return "Example"; }
  public String description() { return "One clear capability."; }
  public int icon() { return R.drawable.op_ic_feature_example; }
  public List<Fix> fixes() { return List.of(FIX); }
  public View createPage(Context context, FeatureHost host) {
    LinearLayout page = Views.page(context);
    Views.header(page, title(), description(), /* refresh */ null);
    LinearLayout card = Views.fixCard(page, FIX);
    // Add status rows and confirmed actions to card. Read status automatically; confirm writes.
    return Views.scroll(page);
  }
}
```

Prefer a small explicit contract over a generic root-command engine or unrestricted plugin system. If two features genuinely share behavior, extract the mechanism into core; keep device policy decisions in the feature modules.
