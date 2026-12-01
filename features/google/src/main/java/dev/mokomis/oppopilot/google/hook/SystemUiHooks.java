// SPDX-License-Identifier: GPL-3.0-only
// Adapted from ColorCTS ColorOSSystemUIHooker and GenericPressHooker
// (MIT, see THIRD_PARTY_LICENSE_COLORCTS.txt).
package dev.mokomis.oppopilot.google.hook;

import android.content.Intent;
import android.view.View;
import dev.mokomis.oppopilot.google.GoogleSettings;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.*;
import java.util.*;
import java.util.regex.Pattern;

/**
 * SystemUI: turn on the gesture-handle long-press and send it, and ColorOS's own screen-recognition
 * launch, to Circle to Search. ColorOS 17 moved several handlers, so besides the OEM classes this
 * watches framework entry points every long-press passes through. All hooks pass through to
 * ColorOS while the switch is off.
 */
final class SystemUiHooks {
  private SystemUiHooks() {}

  private static final String[] FEATURE_OPTION = {
    "com.oplusos.systemui.common.feature.CustomizeFeatureOption",
    "com.oplus.systemui.common.feature.CustomizeFeatureOption",
    "com.oplus.systemui.feature.CustomizeFeatureOption",
  };
  private static final String[] NAVBAR_UTILS = {
    "com.oplus.systemui.navigationbar.utils.OplusNavBarUtils",
    "com.oplus.systemui.navigationbar.util.OplusNavBarUtils",
    "com.oplusos.systemui.navigationbar.utils.OplusNavBarUtils",
  };
  private static final String[] HANDLE_CONTROLLER = {
    "com.oplus.systemui.navigationbar.gesture.otherbusiness.GestureHomeHandleEventController",
    "com.oplus.systemui.navigationbar.gesture.business.GestureHomeHandleEventController",
    "com.oplus.systemui.navigationbar.gesture.GestureHomeHandleEventController",
  };

  /** Views and listeners that belong to the gesture bar. */
  private static final Pattern HANDLE =
      Pattern.compile(
          "(?i)(navigationhandle|homehandle|gesturehandle|navhandle|handleview|navigationbar|navbar|gesturehome|bottomgesture|oplusgesture)");

  /** Intents ColorOS China fires on a handle long-press instead of Circle to Search. */
  private static final Pattern OCR_INTENT =
      Pattern.compile(
          "(?i)(ocr|colordirect|directservice|breeno|xiaobu|screenrecogn|recognize_screen|circletosearch|circle_to_search)");

  private static volatile long lastTrigger;
  private static long installedAt;
  private static Field monitorField, innerMonitorField;
  private static Method forcePilfer, pilfer;
  private static volatile Object cachedMonitor, controller;

  private static final XposedInterface.Hooker TRUE_WHEN_ON =
      chain -> HookEnv.on(GoogleSettings.CTS) ? true : chain.proceed();

  // Runs inside SystemUI (platform-signed), where hidden API restrictions don't apply.
  @android.annotation.SuppressLint({"BlockedPrivateApi", "PrivateApi"})
  static void install(ClassLoader cl) {
    installedAt = System.currentTimeMillis();

    // 1. Feature flags (fields set once at startup; getters hooked).
    try {
      Class<?> options = HookEnv.firstClass(cl, FEATURE_OPTION);
      if (options != null) {
        for (Field f : options.getDeclaredFields())
          if (Modifier.isStatic(f.getModifiers())
              && f.getType() == boolean.class
              && f.getName().toLowerCase(Locale.ROOT).contains("circletosearch")) {
            f.setAccessible(true);
            f.setBoolean(null, true);
          }
        for (Method m : options.getDeclaredMethods())
          if (m.getName().toLowerCase(Locale.ROOT).contains("circletosearch")
              && m.getReturnType() == boolean.class) HookEnv.hook(m, TRUE_WHEN_ON);
      }
    } catch (Throwable t) {
      HookEnv.error("SystemUI feature flags", t);
    }

    // 2. isEnableOcrScreen: the master gate for long-pressing the handle.
    try {
      Class<?> utils = HookEnv.firstClass(cl, NAVBAR_UTILS);
      if (utils != null) {
        Set<Method> gates = new LinkedHashSet<>(HookEnv.methods(utils, "isEnableOcrScreen"));
        for (Method m : utils.getDeclaredMethods()) {
          String n = m.getName().toLowerCase(Locale.ROOT);
          if (m.getReturnType() == boolean.class && (n.contains("circletosearch") || n.contains("enablects")))
            gates.add(m);
        }
        for (Method m : gates) HookEnv.hook(m, TRUE_WHEN_ON);
      }
    } catch (Throwable t) {
      HookEnv.error("SystemUI long-press gate", t);
    }

    Class<?> handle = HookEnv.firstClass(cl, HANDLE_CONTROLLER);

    // 3. The gesture-handle long-press itself.
    if (handle != null)
      for (Method m : handle.getDeclaredMethods())
        if (m.getName().equals("onLongClick")
            || m.getName().equals("onLongPress")
            || m.getName().equals("handleLongPress")) HookEnv.hook(m, oemTrigger(m));

    // 4. AssistManager fallback.
    Class<?> assist = HookEnv.optionalClass(cl, "com.android.systemui.assist.AssistManager");
    if (assist != null)
      for (Method m : assist.getDeclaredMethods())
        if (m.getName().equals("startAssist")) HookEnv.hook(m, oemTrigger(m));

    // 5–6. Input monitor, so the press can be pilfered from the app underneath.
    try {
      Class<?> compat = cl.loadClass("com.android.systemui.shared.system.InputMonitorCompat");
      innerMonitorField = HookEnv.field(compat, "mInputMonitor", "inputMonitor");
      forcePilfer = HookEnv.firstMethod(compat, "forcePilferPointers", "pilferPointers");
      pilfer = cl.loadClass("android.view.InputMonitor").getDeclaredMethod("pilferPointers");
      if (handle != null) {
        monitorField = HookEnv.field(handle, "mInputMonitor", "inputMonitor");
        for (Method m : handle.getDeclaredMethods())
          if (m.getParameterCount() == 1 && m.getParameterTypes()[0] == compat)
            HookEnv.hook(
                m,
                chain -> {
                  cachedMonitor = chain.getArg(0);
                  controller = chain.getThisObject();
                  return chain.proceed();
                });
      }
    } catch (Throwable t) {
      HookEnv.error("SystemUI input monitor", t);
    }

    installGeneric(cl);
  }

  private static XposedInterface.Hooker oemTrigger(Method m) {
    boolean bool = HookEnv.returnsBoolean(m);
    String label = m.getName();
    return chain -> {
      if (!HookEnv.on(GoogleSettings.CTS)) return chain.proceed();
      if (chain.getThisObject() != null && controller == null) controller = chain.getThisObject();
      Object consumed = bool ? Boolean.TRUE : null;
      long now = System.currentTimeMillis();
      if (now - lastTrigger < 500L) return consumed;
      lastTrigger = now;
      trigger("OEM " + label);
      return consumed;
    };
  }

  private static void trigger(String source) {
    pilferPointers();
    SearchTrigger.schedule("SystemUI: " + source);
  }

  private static void pilferPointers() {
    try {
      Object monitor = cachedMonitor;
      if (monitor == null && monitorField != null) {
        boolean isStatic = Modifier.isStatic(monitorField.getModifiers());
        if (isStatic || controller != null) monitor = monitorField.get(isStatic ? null : controller);
      }
      if (monitor == null) return;
      try {
        if (forcePilfer != null) forcePilfer.invoke(monitor);
      } catch (Throwable ignored) {
      }
      Object inner = innerMonitorField == null ? null : innerMonitorField.get(monitor);
      if (inner != null && pilfer != null) pilfer.invoke(inner);
    } catch (Throwable t) {
      HookEnv.error("pilfer failed", t);
    }
  }

  // ---- Name-independent hooks ----

  @android.annotation.SuppressLint({"SoonBlockedPrivateApi", "PrivateApi"})
  private static void installGeneric(ClassLoader cl) {
    // Any GestureDetector long-press whose listener belongs to the gesture bar.
    try {
      Class<?> gd = cl.loadClass("android.view.GestureDetector");
      Method dispatch = gd.getDeclaredMethod("dispatchLongPress");
      Field listener = HookEnv.field(gd, "mListener");
      HookEnv.hook(
          dispatch,
          chain -> {
            if (!HookEnv.on(GoogleSettings.CTS) || listener == null) return chain.proceed();
            Object l = listener.get(chain.getThisObject());
            String name = l == null ? "" : l.getClass().getName();
            if (HANDLE.matcher(name).find() || name.contains("Cui")) {
              fire("GestureDetector " + name);
              return null; // swallow ColorOS's own long-press action
            }
            return chain.proceed();
          });
    } catch (Throwable t) {
      HookEnv.error("GestureDetector hook", t);
    }

    // Any View long-click on the handle.
    try {
      for (Method m : HookEnv.methods(View.class, "performLongClick"))
        HookEnv.hook(
            m,
            chain -> {
              if (!HookEnv.on(GoogleSettings.CTS) || !(chain.getThisObject() instanceof View))
                return chain.proceed();
              View v = (View) chain.getThisObject();
              String id = "";
              try {
                if (v.getId() != View.NO_ID) id = v.getResources().getResourceEntryName(v.getId());
              } catch (Throwable ignored) {
              }
              boolean isHandle = HANDLE.matcher(id).find();
              for (Class<?> k = v.getClass(); !isHandle && k != null && k != View.class; k = k.getSuperclass())
                isHandle = HANDLE.matcher(k.getName()).find();
              if (!isHandle) return chain.proceed();
              fire("View " + v.getClass().getName());
              return true;
            });
    } catch (Throwable t) {
      HookEnv.error("performLongClick hook", t);
    }

    // ColorOS's own screen-recognition launch, replaced with Circle to Search. Only user-driven
    // ones: starts during SystemUI's first minute are left alone.
    try {
      Class<?> ctx = cl.loadClass("android.app.ContextImpl");
      for (String name :
          new String[] {
            "startActivity", "startActivityAsUser", "startService", "startServiceAsUser",
            "startForegroundService", "startForegroundServiceAsUser"
          })
        for (Method m : HookEnv.methods(ctx, name))
          HookEnv.hook(
              m,
              chain -> {
                if (!HookEnv.on(GoogleSettings.CTS)
                    || System.currentTimeMillis() - installedAt < 60_000L) return chain.proceed();
                Intent intent = null;
                for (Object a : chain.getArgs()) if (a instanceof Intent) intent = (Intent) a;
                if (intent == null || !OCR_INTENT.matcher(describe(intent)).find())
                  return chain.proceed();
                HookEnv.info("replaced ColorOS intent via " + name + ": " + describe(intent));
                fire("intent");
                return null;
              });
    } catch (Throwable t) {
      HookEnv.error("intent hooks", t);
    }
  }

  private static void fire(String source) {
    long now = System.currentTimeMillis();
    if (now - lastTrigger < 800L) return;
    lastTrigger = now;
    trigger(source);
  }

  private static String describe(Intent i) {
    return "action="
        + i.getAction()
        + " pkg="
        + i.getPackage()
        + " cmp="
        + (i.getComponent() == null ? null : i.getComponent().flattenToShortString())
        + " extras="
        + extrasKeys(i);
  }

  private static String extrasKeys(Intent i) {
    try {
      return i.getExtras() == null ? "" : String.join(",", i.getExtras().keySet());
    } catch (Throwable t) {
      return "";
    }
  }
}
