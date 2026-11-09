import type { CapacitorConfig } from '@capacitor/cli';

/**
 * The iOS and Android apps. They load the Angular build from `webDir`.
 * Build and copy with: npm run cap:android  (or cap:ios on a Mac).
 */
/** Store builds: set by `npm run cap:android:release`, or INKDAY_RELEASE=true. */
const isRelease =
  process.env['INKDAY_RELEASE'] === 'true' || (process.env['npm_lifecycle_event'] ?? '').includes('release');

const config: CapacitorConfig = {
  appId: 'com.inkfold.app',
  appName: 'Inkfold',
  webDir: 'dist/inkday-diary/browser',
  android: {
    // Development builds talk to the API on your PC over plain HTTP (http://10.0.2.2:8080 from the
    // emulator) while the app itself is served from https://localhost. Release builds must use HTTPS:
    // `npm run cap:android:release` (or INKDAY_RELEASE=true) switches plain HTTP off.
    allowMixedContent: !isRelease,
  },
  plugins: {
    SystemBars: {
      // Edge-to-edge: the app draws behind the status and navigation bars and pads itself with
      // env(safe-area-inset-*), the same way it does on iPhones with a notch.
      insetsHandling: 'native',
      initialViewportFitValueHint: 'cover',
    },
    SplashScreen: {
      launchShowDuration: 3000,
      launchAutoHide: false,
      backgroundColor: '#f2f4f8',
      showSpinner: false,
    },
    LocalNotifications: {
      iconColor: '#2D47A0',
    },
    Keyboard: {
      resize: 'body',
    },
  },
};

export default config;
