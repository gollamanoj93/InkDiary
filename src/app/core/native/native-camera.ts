import { Camera, MediaTypeSelection } from '@capacitor/camera';

const cancelled = (error: unknown) => /cancel/i.test(String((error as Error)?.message ?? error));

async function toFile(webPath: string, name: string): Promise<File> {
  const blob = await (await fetch(webPath)).blob();
  return new File([blob], name, { type: blob.type || 'image/jpeg' });
}

/** Opens the phone's camera for one photo. Null if the person backs out. */
export async function takePhotoNatively(): Promise<File | null> {
  try {
    const photo = await Camera.takePhoto({ quality: 92, correctOrientation: true });
    return photo.webPath ? await toFile(photo.webPath, 'page.jpg') : null;
  } catch (error) {
    if (cancelled(error)) return null;
    throw error;
  }
}

/** Opens the phone's photo picker, allowing several photos (one page each). */
export async function choosePhotosNatively(): Promise<File[]> {
  try {
    const { results } = await Camera.chooseFromGallery({ mediaType: MediaTypeSelection.Photo, allowMultipleSelection: true });
    const files: File[] = [];
    for (const [i, result] of results.entries()) {
      if (result.webPath) files.push(await toFile(result.webPath, `page-${i + 1}.jpg`));
    }
    return files;
  } catch (error) {
    if (cancelled(error)) return [];
    throw error;
  }
}
