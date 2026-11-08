import { Capacitor } from '@capacitor/core';

/** True inside the iOS or Android app, false in a browser. */
export const isNativeApp = (): boolean => Capacitor.isNativePlatform();

/** 'android', 'ios' or 'web'. */
export const appPlatform = (): string => Capacitor.getPlatform();
