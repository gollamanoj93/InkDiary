/** A failure in the device-only diary, with a message meant for the person using the app. */
export class GuestModeError extends Error {
  override readonly name = 'GuestModeError';
}
