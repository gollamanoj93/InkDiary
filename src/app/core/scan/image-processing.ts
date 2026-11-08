/**
 * Image processing for DocScanner, done entirely in the browser on canvases:
 * loading and downscaling photos, rotating, straightening a photographed page from its four
 * corners (perspective correction), and document filters.
 */

export interface Point {
  x: number;
  y: number;
}

export type ScanFilter = 'original' | 'enhance' | 'grayscale' | 'bw';

export const SCAN_FILTERS: { value: ScanFilter; label: string }[] = [
  { value: 'enhance', label: 'Enhanced' },
  { value: 'original', label: 'Original' },
  { value: 'grayscale', label: 'Grayscale' },
  { value: 'bw', label: 'Black & white' },
];

/** Longest side kept for a page: about 260 dpi for an A4 sheet, which keeps files reasonable. */
export const MAX_SIDE = 2200;

function newCanvas(width: number, height: number): HTMLCanvasElement {
  const canvas = document.createElement('canvas');
  canvas.width = Math.max(1, Math.round(width));
  canvas.height = Math.max(1, Math.round(height));
  return canvas;
}

function context(canvas: HTMLCanvasElement): CanvasRenderingContext2D {
  const ctx = canvas.getContext('2d', { willReadFrequently: true });
  if (!ctx) throw new Error('This browser cannot process images.');
  return ctx;
}

/** Draws an image source onto a new canvas, scaled down so its longer side is at most `maxSide`. */
export function toCanvas(source: CanvasImageSource, width: number, height: number, maxSide = MAX_SIDE): HTMLCanvasElement {
  const scale = Math.min(1, maxSide / Math.max(width, height));
  const canvas = newCanvas(width * scale, height * scale);
  const ctx = context(canvas);
  ctx.imageSmoothingQuality = 'high';
  ctx.drawImage(source, 0, 0, canvas.width, canvas.height);
  return canvas;
}

/** Loads a photo, honouring its EXIF orientation. */
export async function loadImageFile(file: Blob): Promise<HTMLCanvasElement> {
  let bitmap: ImageBitmap;
  try {
    bitmap = await createImageBitmap(file, { imageOrientation: 'from-image' });
  } catch {
    throw new Error('That file isn’t an image this browser can open. Use JPEG, PNG or WebP.');
  }
  try {
    return toCanvas(bitmap, bitmap.width, bitmap.height);
  } finally {
    bitmap.close();
  }
}

/** The current frame of a playing video (the camera), as a canvas. */
export function captureVideoFrame(video: HTMLVideoElement): HTMLCanvasElement {
  return toCanvas(video, video.videoWidth, video.videoHeight);
}

/** Rotates by a quarter turn: 1 = clockwise, -1 = anticlockwise. */
export function rotateQuarter(source: HTMLCanvasElement, direction: 1 | -1): HTMLCanvasElement {
  const canvas = newCanvas(source.height, source.width);
  const ctx = context(canvas);
  ctx.translate(canvas.width / 2, canvas.height / 2);
  ctx.rotate((direction * Math.PI) / 2);
  ctx.drawImage(source, -source.width / 2, -source.height / 2);
  return canvas;
}

/** Corners covering the whole image, in order top-left, top-right, bottom-right, bottom-left. */
export function fullFrame(canvas: HTMLCanvasElement): Point[] {
  const w = canvas.width;
  const h = canvas.height;
  return [{ x: 0, y: 0 }, { x: w, y: 0 }, { x: w, y: h }, { x: 0, y: h }];
}

function isFullFrame(corners: Point[], canvas: HTMLCanvasElement): boolean {
  return fullFrame(canvas).every((p, i) => Math.abs(p.x - corners[i].x) < 1 && Math.abs(p.y - corners[i].y) < 1);
}

const distance = (a: Point, b: Point) => Math.hypot(a.x - b.x, a.y - b.y);

/**
 * Solves the 3×3 projective transform (as 8 coefficients) mapping each `from` point onto the
 * matching `to` point, by Gaussian elimination on the standard 8×8 system.
 */
function homography(from: Point[], to: Point[]): number[] {
  const a: number[][] = [];
  for (let i = 0; i < 4; i++) {
    const { x, y } = from[i];
    const { x: X, y: Y } = to[i];
    a.push([x, y, 1, 0, 0, 0, -x * X, -y * X, X]);
    a.push([0, 0, 0, x, y, 1, -x * Y, -y * Y, Y]);
  }
  for (let col = 0; col < 8; col++) {
    let pivot = col;
    for (let row = col + 1; row < 8; row++) if (Math.abs(a[row][col]) > Math.abs(a[pivot][col])) pivot = row;
    [a[col], a[pivot]] = [a[pivot], a[col]];
    if (Math.abs(a[col][col]) < 1e-10) throw new Error('Those corners don’t form a page. Spread them apart.');
    for (let row = 0; row < 8; row++) {
      if (row === col) continue;
      const factor = a[row][col] / a[col][col];
      for (let k = col; k < 9; k++) a[row][k] -= factor * a[col][k];
    }
  }
  return a.map((row, i) => row[8] / row[i]);
}

/**
 * Straightens the area inside `corners` into a flat rectangle, as if the page had been
 * photographed head-on. Each output pixel is sampled from the source with bilinear filtering.
 */
export function warpPerspective(source: HTMLCanvasElement, corners: Point[]): HTMLCanvasElement {
  if (isFullFrame(corners, source)) return source;
  const [tl, tr, br, bl] = corners;
  let outW = Math.max(distance(tl, tr), distance(bl, br));
  let outH = Math.max(distance(tl, bl), distance(tr, br));
  const scale = Math.min(1, MAX_SIDE / Math.max(outW, outH));
  outW = Math.max(1, Math.round(outW * scale));
  outH = Math.max(1, Math.round(outH * scale));

  const h = homography([{ x: 0, y: 0 }, { x: outW, y: 0 }, { x: outW, y: outH }, { x: 0, y: outH }], corners);
  const sw = source.width;
  const sh = source.height;
  const src = context(source).getImageData(0, 0, sw, sh).data;
  const output = newCanvas(outW, outH);
  const outCtx = context(output);
  const image = outCtx.createImageData(outW, outH);
  const out = image.data;

  for (let y = 0; y < outH; y++) {
    for (let x = 0; x < outW; x++) {
      const denom = h[6] * x + h[7] * y + 1;
      const sx = Math.min(sw - 1.001, Math.max(0, (h[0] * x + h[1] * y + h[2]) / denom));
      const sy = Math.min(sh - 1.001, Math.max(0, (h[3] * x + h[4] * y + h[5]) / denom));
      const x0 = sx | 0;
      const y0 = sy | 0;
      const fx = sx - x0;
      const fy = sy - y0;
      const i00 = (y0 * sw + x0) * 4;
      const i10 = i00 + 4;
      const i01 = i00 + sw * 4;
      const i11 = i01 + 4;
      const o = (y * outW + x) * 4;
      for (let c = 0; c < 3; c++) {
        const top = src[i00 + c] + (src[i10 + c] - src[i00 + c]) * fx;
        const bottom = src[i01 + c] + (src[i11 + c] - src[i01 + c]) * fx;
        out[o + c] = top + (bottom - top) * fy;
      }
      out[o + 3] = 255;
    }
  }
  outCtx.putImageData(image, 0, 0);
  return output;
}

/** Applies a document filter, returning a new canvas (or the same one for "original"). */
export function applyFilter(source: HTMLCanvasElement, filter: ScanFilter): HTMLCanvasElement {
  if (filter === 'original') return source;
  const output = newCanvas(source.width, source.height);
  const ctx = context(output);
  const image = context(source).getImageData(0, 0, source.width, source.height);
  const d = image.data;
  if (filter === 'enhance') enhance(d);
  else if (filter === 'grayscale') grayscale(d);
  else blackAndWhite(d, source.width, source.height);
  ctx.putImageData(image, 0, 0);
  return output;
}

const luminance = (d: Uint8ClampedArray, i: number) => 0.299 * d[i] + 0.587 * d[i + 1] + 0.114 * d[i + 2];

/** Stretches contrast between the 2nd and 98th brightness percentiles, so paper turns white and ink dark. */
function enhance(d: Uint8ClampedArray): void {
  const histogram = new Uint32Array(256);
  const pixels = d.length / 4;
  for (let i = 0; i < d.length; i += 4) histogram[luminance(d, i) | 0]++;
  let low = 0;
  let high = 255;
  for (let sum = 0; low < 255 && (sum += histogram[low]) < pixels * 0.02; low++);
  for (let sum = 0; high > 0 && (sum += histogram[high]) < pixels * 0.02; high--);
  if (high - low < 10) return;
  const scale = 255 / (high - low);
  for (let i = 0; i < d.length; i += 4) {
    for (let c = 0; c < 3; c++) d[i + c] = (d[i + c] - low) * scale;
  }
}

function grayscale(d: Uint8ClampedArray): void {
  for (let i = 0; i < d.length; i += 4) {
    const l = luminance(d, i);
    d[i] = d[i + 1] = d[i + 2] = l;
  }
}

/**
 * Adaptive threshold (Bradley–Roth): each pixel is compared with the average of its
 * neighbourhood, so uneven lighting and shadows across the page don't turn into black patches.
 */
function blackAndWhite(d: Uint8ClampedArray, width: number, height: number): void {
  const gray = new Float32Array(width * height);
  for (let p = 0, i = 0; p < gray.length; p++, i += 4) gray[p] = luminance(d, i);
  const integral = new Float64Array((width + 1) * (height + 1));
  for (let y = 1; y <= height; y++) {
    let rowSum = 0;
    for (let x = 1; x <= width; x++) {
      rowSum += gray[(y - 1) * width + (x - 1)];
      integral[y * (width + 1) + x] = integral[(y - 1) * (width + 1) + x] + rowSum;
    }
  }
  const half = Math.max(8, Math.round(Math.max(width, height) / 32));
  const threshold = 0.12;
  for (let y = 0; y < height; y++) {
    const y1 = Math.max(0, y - half);
    const y2 = Math.min(height, y + half + 1);
    for (let x = 0; x < width; x++) {
      const x1 = Math.max(0, x - half);
      const x2 = Math.min(width, x + half + 1);
      const count = (x2 - x1) * (y2 - y1);
      const sum =
        integral[y2 * (width + 1) + x2] - integral[y1 * (width + 1) + x2] -
        integral[y2 * (width + 1) + x1] + integral[y1 * (width + 1) + x1];
      const value = gray[y * width + x] * count < sum * (1 - threshold) ? 0 : 255;
      const i = (y * width + x) * 4;
      d[i] = d[i + 1] = d[i + 2] = value;
    }
  }
}

export function canvasToBlob(canvas: HTMLCanvasElement, type: 'image/jpeg' | 'image/png', quality = 0.88): Promise<Blob> {
  return new Promise((resolve, reject) =>
    canvas.toBlob((blob) => (blob ? resolve(blob) : reject(new Error('Could not encode the image.'))), type, quality),
  );
}

/** A small JPEG preview for lists. */
export function previewDataUrl(canvas: HTMLCanvasElement, maxSide: number): string {
  return toCanvas(canvas, canvas.width, canvas.height, maxSide).toDataURL('image/jpeg', 0.75);
}

export function thumbnailBlob(canvas: HTMLCanvasElement): Promise<Blob> {
  return canvasToBlob(toCanvas(canvas, canvas.width, canvas.height, 360), 'image/jpeg', 0.8);
}
