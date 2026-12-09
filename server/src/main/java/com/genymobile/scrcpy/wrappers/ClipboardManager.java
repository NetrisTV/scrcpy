package com.genymobile.scrcpy.wrappers;

import com.genymobile.scrcpy.Ln;

import android.content.ClipData;
import android.content.IOnPrimaryClipChangedListener;
import android.os.IInterface;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * IClipboard method signatures change across Android releases, e.g.:
 *   getPrimaryClip(String pkg)                                   < 10
 *   getPrimaryClip(String pkg, int userId)                       10
 *   getPrimaryClip(String pkg, String attributionTag, int userId) 11-13
 *   getPrimaryClip(String pkg, String attributionTag, int userId, int deviceId) 14+
 * Instead of hardcoding one signature per SDK level, pick the method by name whose
 * parameters we know how to fill: the leading object (ClipData / listener), then
 * the first String = package name, further Strings = null (attribution tag),
 * the first int = user id, further ints = 0 (device id, DEVICE_ID_DEFAULT).
 */
public class ClipboardManager {
    private final IInterface manager;
    private Method getPrimaryClipMethod;
    private Method setPrimaryClipMethod;
    private Method addPrimaryClipChangedListener;
    private Method removePrimaryClipChangedListener;

    public ClipboardManager(IInterface manager) {
        this.manager = manager;
    }

    private Method findMethod(String name, Class<?> leading) throws NoSuchMethodException {
        Method best = null;
        for (Method m : manager.getClass().getMethods()) {
            if (!m.getName().equals(name)) {
                continue;
            }
            Class<?>[] types = m.getParameterTypes();
            int start = 0;
            if (leading != null) {
                if (types.length == 0 || types[0] != leading) {
                    continue;
                }
                start = 1;
            }
            boolean ok = true;
            for (int i = start; i < types.length; i++) {
                if (types[i] != String.class && types[i] != int.class) {
                    ok = false;
                    break;
                }
            }
            if (!ok) {
                continue;
            }
            // prefer the longest matching signature (newest API)
            if (best == null || types.length > best.getParameterTypes().length) {
                best = m;
            }
        }
        if (best == null) {
            throw new NoSuchMethodException("IClipboard." + name);
        }
        return best;
    }

    private Object invoke(Method method, Object leading) throws InvocationTargetException, IllegalAccessException {
        Class<?>[] types = method.getParameterTypes();
        Object[] args = new Object[types.length];
        int start = 0;
        if (leading != null) {
            args[0] = leading;
            start = 1;
        }
        boolean pkgSet = false;
        boolean userSet = false;
        for (int i = start; i < types.length; i++) {
            if (types[i] == String.class) {
                args[i] = pkgSet ? null : ServiceManager.PACKAGE_NAME;
                pkgSet = true;
            } else {
                args[i] = userSet ? 0 : ServiceManager.USER_ID;
                userSet = true;
            }
        }
        return method.invoke(manager, args);
    }

    public CharSequence getText() {
        try {
            if (getPrimaryClipMethod == null) {
                getPrimaryClipMethod = findMethod("getPrimaryClip", null);
            }
            ClipData clipData = (ClipData) invoke(getPrimaryClipMethod, null);
            if (clipData == null || clipData.getItemCount() == 0) {
                return null;
            }
            return clipData.getItemAt(0).getText();
        } catch (InvocationTargetException | IllegalAccessException | NoSuchMethodException e) {
            Ln.e("Could not invoke method", e);
            return null;
        }
    }

    public boolean setText(CharSequence text) {
        try {
            if (setPrimaryClipMethod == null) {
                setPrimaryClipMethod = findMethod("setPrimaryClip", ClipData.class);
            }
            ClipData clipData = ClipData.newPlainText(null, text);
            invoke(setPrimaryClipMethod, clipData);
            return true;
        } catch (InvocationTargetException | IllegalAccessException | NoSuchMethodException e) {
            Ln.e("Could not invoke method", e);
            return false;
        }
    }

    public boolean addPrimaryClipChangedListener(IOnPrimaryClipChangedListener listener) {
        try {
            if (addPrimaryClipChangedListener == null) {
                addPrimaryClipChangedListener = findMethod("addPrimaryClipChangedListener", IOnPrimaryClipChangedListener.class);
            }
            invoke(addPrimaryClipChangedListener, listener);
            return true;
        } catch (InvocationTargetException | IllegalAccessException | NoSuchMethodException e) {
            Ln.e("Could not invoke method", e);
            return false;
        }
    }

    public boolean removePrimaryClipChangedListener(IOnPrimaryClipChangedListener listener) {
        try {
            if (removePrimaryClipChangedListener == null) {
                removePrimaryClipChangedListener = findMethod("removePrimaryClipChangedListener", IOnPrimaryClipChangedListener.class);
            }
            invoke(removePrimaryClipChangedListener, listener);
            return true;
        } catch (InvocationTargetException | IllegalAccessException | NoSuchMethodException e) {
            Ln.e("Could not invoke method", e);
            return false;
        }
    }
}
