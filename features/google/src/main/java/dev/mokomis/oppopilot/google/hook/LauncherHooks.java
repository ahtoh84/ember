// SPDX-License-Identifier: GPL-3.0-only
// Adapted from ColorCTS ColorOSLauncherHooker (MIT, see THIRD_PARTY_LICENSE_COLORCTS.txt).
package dev.mokomis.oppopilot.google.hook;

import android.content.Context;
import android.view.MotionEvent;
import dev.mokomis.oppopilot.google.GoogleSettings;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.*;
import java.util.*;

/**
 * System Launcher (quickstep): turn on the gesture-bar long-press (CUI) and send it to Circle to
 * Search instead of Breeno. Every hook passes through to ColorOS while the switch is off.
 */
final class LauncherHooks {
  private LauncherHooks() {}

  private static final String[] CUI_CONSUMER = {
    "com.android.quickstep.inputconsumers.OplusCuiInputConsumer",
    "com.oplus.quickstep.inputconsumers.OplusCuiInputConsumer",
    "com.android.quickstep.inputconsumers.oplus.OplusCuiInputConsumer",
  };

  private static volatile long lastTrigger;
  private static boolean tablet;
  private static Method taskbarContext, stashedHandle, restoreAnimation;
  private static volatile Field detectorField, holdField;

  private static final XposedInterface.Hooker TRUE_WHEN_ON =
      chain -> HookEnv.on(GoogleSettings.CTS) ? true : chain.proceed();

  static void install(ClassLoader cl) {
    tablet = HookEnv.optionalClass(cl, "com.android.launcher3.taskbar.TaskbarUtils") != null;

    // 1. Launcher feature flags for Circle to Search.
    try {
      Class<?> options =
          HookEnv.firstClass(
              cl,
              "com.android.common.config.FeatureOption",
              "com.oplus.launcher.common.config.FeatureOption",
              "com.android.launcher.config.FeatureOption");
      if (options != null)
        for (Method m : options.getDeclaredMethods())
          if (m.getName().toLowerCase(Locale.ROOT).contains("circletosearch")
              && m.getReturnType() == boolean.class) HookEnv.hook(m, TRUE_WHEN_ON);
    } catch (Throwable t) {
      HookEnv.error("launcher feature flags", t);
    }

    Class<?> consumer = HookEnv.firstClass(cl, CUI_CONSUMER);
    if (consumer == null) return;
    Class<?> companion = HookEnv.optionalClass(cl, consumer.getName() + "$Companion");
    List<Class<?>> owners = new ArrayList<>();
    if (companion != null) owners.add(companion);
    owners.add(consumer);

    // 2. CUI (gesture-bar long-press) support checks.
    try {
      for (Class<?> c : owners)
        for (Method m : c.getDeclaredMethods())
          if (m.getName().toLowerCase(Locale.ROOT).startsWith("iscuisupport")
              && m.getReturnType() == boolean.class) HookEnv.hook(m, TRUE_WHEN_ON);
    } catch (Throwable t) {
      HookEnv.error("CUI support hooks", t);
    }

    // 3. ColorOS 16: the consumer's GestureDetector listener. The synthetic name varies by build.
    try {
      List<String> suffixes =
          new ArrayList<>(Arrays.asList("$mGestureDetector$1", "$mGestureListener$1", "$gestureListener$1"));
      for (int i = 1; i <= 12; i++) suffixes.add("$" + i);
      for (String suffix : suffixes) {
        Class<?> c = HookEnv.optionalClass(cl, consumer.getName() + suffix);
        if (c == null) continue;
        Method m;
        try {
          m = c.getDeclaredMethod("onLongPress", MotionEvent.class);
        } catch (NoSuchMethodException e) {
          continue;
        }
        HookEnv.hook(m, LauncherHooks::listenerLongPress);
        break;
      }
    } catch (Throwable t) {
      HookEnv.error("gesture listener hook", t);
    }

    // 3b. ColorOS 17 (China builds): the long-press calls Companion.<start>(int type, Context), which
    //     opens Circle to Search only on export builds and otherwise starts Breeno. Replace it, and
    //     hook the obfuscated callback as a fallback for paths that never reach it.
    try {
      for (Class<?> c : owners)
        for (Method m : c.getDeclaredMethods()) {
          Class<?>[] p = m.getParameterTypes();
          if (m.getReturnType() == void.class
              && p.length == 2
              && p[0] == int.class
              && Context.class.isAssignableFrom(p[1])) {
            HookEnv.hook(
                m,
                chain -> {
                  if (!HookEnv.on(GoogleSettings.CTS)) return chain.proceed();
                  trigger("CUI starter type " + chain.getArg(0));
                  return null;
                });
            HookEnv.deoptimize(m);
          }
        }
      String pkg = consumer.getName().substring(0, consumer.getName().lastIndexOf('.') + 1);
      for (String name : HookEnv.classNames(cl, pkg)) {
        if (name.substring(pkg.length()).contains(".")) continue;
        Class<?> c = HookEnv.optionalClass(cl, name);
        if (c == null) continue;
        boolean holdsConsumer = false;
        for (Field f : c.getDeclaredFields()) holdsConsumer |= f.getType() == consumer;
        if (!holdsConsumer) continue;
        Method m;
        try {
          m = c.getDeclaredMethod("onLongPress", MotionEvent.class);
        } catch (NoSuchMethodException e) {
          continue;
        }
        HookEnv.hook(
            m,
            chain -> {
              if (!HookEnv.on(GoogleSettings.CTS)) return chain.proceed();
              long before = lastTrigger;
              Object result = null;
              try {
                result = chain.proceed();
              } catch (Throwable t) {
                HookEnv.error("ColorOS long-press callback threw", t);
              }
              if (lastTrigger == before) trigger("CUI long-press fallback");
              return result;
            });
        HookEnv.deoptimize(m);
      }
    } catch (Throwable t) {
      HookEnv.error("ColorOS 17 CUI hooks", t);
    }

    // 3c. Hold time: the consumer's gesture detector hard-codes an 800 ms long-press timeout.
    try {
      for (Constructor<?> k : consumer.getDeclaredConstructors())
        HookEnv.hook(
            k,
            chain -> {
              Object r = chain.proceed();
              int hold = HookEnv.setting(GoogleSettings.HOLD);
              if (hold != 0 && HookEnv.on(GoogleSettings.CTS)) setHold(chain.getThisObject(), hold);
              return r;
            });
    } catch (Throwable t) {
      HookEnv.error("hold-time hook", t);
    }

    // 4. Tablet: cache the taskbar context to reset the handle's press animation.
    if (tablet)
      try {
        Class<?> utils = cl.loadClass("com.android.launcher3.taskbar.TaskbarUtils");
        for (Method m : HookEnv.methods(utils, "getTaskbarActivityContext"))
          if (m.getParameterCount() == 0) taskbarContext = m;
      } catch (Throwable t) {
        HookEnv.error("taskbar lookup", t);
      }
  }

  /** Debounced: open Circle to Search after the configured delay. */
  private static boolean trigger(String source) {
    long now = System.currentTimeMillis();
    if (now - lastTrigger < 500L) return false;
    lastTrigger = now;
    SearchTrigger.schedule("launcher: " + source);
    return true;
  }

  private static Object listenerLongPress(XposedInterface.Chain chain) throws Throwable {
    if (!HookEnv.on(GoogleSettings.CTS)) return chain.proceed();
    if (!trigger("gesture listener")) return null;
    Object event = chain.getArg(0);
    // Mark the consumer active so the press doesn't fall through to the app below.
    try {
      Field outer = HookEnv.field(chain.getThisObject().getClass(), "this$0");
      Object consumer = outer == null ? null : outer.get(chain.getThisObject());
      Method setActive = consumer == null ? null : HookEnv.firstMethod(consumer.getClass(), "setActive");
      if (setActive != null && event instanceof MotionEvent)
        HookEnv.invokeFlexible(setActive, consumer, event);
    } catch (Throwable t) {
      HookEnv.error("setActive failed", t);
    }
    if (tablet) resetHandleAnimation();
    return null;
  }

  private static void resetHandleAnimation() {
    try {
      Object context = taskbarContext == null ? null : taskbarContext.invoke(null);
      if (context == null) return;
      if (stashedHandle == null)
        stashedHandle = HookEnv.firstMethod(context.getClass(), "getStashedHandleController");
      Object controller = stashedHandle == null ? null : stashedHandle.invoke(context);
      if (controller == null) return;
      if (restoreAnimation == null)
        restoreAnimation =
            HookEnv.firstMethod(controller.getClass(), "startPressRestoreAnimation", "startRestoreAnimation");
      if (restoreAnimation != null) restoreAnimation.invoke(controller);
    } catch (Throwable t) {
      HookEnv.error("handle animation reset failed", t);
    }
  }

  /** Finds (once) the detector field and its 800 ms int field, then writes the chosen hold time. */
  private static void setHold(Object consumer, int hold) {
    try {
      if (consumer == null) return;
      if (detectorField == null || holdField == null) {
        for (Field f : consumer.getClass().getDeclaredFields()) {
          String type = f.getType().getName();
          if (f.getType().isPrimitive() || type.startsWith("java.") || type.startsWith("android."))
            continue;
          f.setAccessible(true);
          Object detector = f.get(consumer);
          if (detector == null) continue;
          for (Field inner : detector.getClass().getDeclaredFields()) {
            if (inner.getType() != int.class) continue;
            inner.setAccessible(true);
            if (inner.getInt(detector) == GoogleSettings.STOCK_HOLD_MS) {
              detectorField = f;
              holdField = inner;
              HookEnv.info("hold-time field " + detector.getClass().getName() + "." + inner.getName());
              break;
            }
          }
          if (holdField != null) break;
        }
        if (holdField == null) return;
      }
      Object detector = detectorField.get(consumer);
      if (detector != null) holdField.setInt(detector, hold);
    } catch (Throwable t) {
      HookEnv.error("setting hold time failed", t);
    }
  }
}
