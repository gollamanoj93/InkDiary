import { Directory, Filesystem } from '@capacitor/filesystem';
import { Share } from '@capacitor/share';

/** Base64 without the "data:…;base64," prefix, as the Filesystem plugin expects. */
function toBase64(blob: Blob): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result).split(',', 2)[1] ?? '');
    reader.onerror = () => reject(reader.error ?? new Error('Could not read the file.'));
    reader.readAsDataURL(blob);
  });
}

/**
 * Opens the phone's share sheet (WhatsApp, Mail, Drive, Save to Files…) for a file. The file is
 * written to the app's cache first, since native apps share files by URI.
 */
export async function shareFileNatively(blob: Blob, fileName: string, title: string): Promise<void> {
  const written = await Filesystem.writeFile({
    path: `share/${fileName}`,
    data: await toBase64(blob),
    directory: Directory.Cache,
    recursive: true,
  });
  try {
    await Share.share({ title, dialogTitle: `Share ${title}`, files: [written.uri] });
  } catch (error) {
    // Closing the share sheet without choosing an app isn't an error.
    if (!/cancel/i.test(String((error as Error)?.message ?? error))) throw error;
  }
}

/** Saves a copy in Documents/Inkfold on the phone and returns where it went. */
export async function saveFileNatively(blob: Blob, fileName: string): Promise<string> {
  await Filesystem.writeFile({
    path: `Inkfold/${fileName}`,
    data: await toBase64(blob),
    directory: Directory.Documents,
    recursive: true,
  });
  return `Documents/Inkfold/${fileName}`;
}
