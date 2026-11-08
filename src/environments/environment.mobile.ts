/**
 * Phone app builds (npm run build:mobile). 10.0.2.2 is how the Android emulator reaches your PC.
 * On a real phone on the same Wi-Fi, use your PC's network address instead, e.g. http://192.168.1.20:8080/api.
 * For the store release, point this at your deployed HTTPS API.
 */
export const environment = {
  apiBaseUrl: 'http://10.0.2.2:8080/api',
};
