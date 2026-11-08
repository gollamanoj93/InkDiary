import {
  applyFilter, fullFrame, Point, previewDataUrl, rotateQuarter, ScanFilter, warpPerspective,
} from '../../../core/scan/image-processing';

/** One page in a scan: the photo, how to crop it, the chosen filter and the processed result. */
export interface ScanPage {
  id: string;
  /** The photo (already rotated), downscaled to at most MAX_SIDE. */
  source: HTMLCanvasElement;
  /** Page corners on the source: top-left, top-right, bottom-right, bottom-left. */
  corners: Point[];
  filter: ScanFilter;
  /** The straightened, filtered page that gets saved. */
  result: HTMLCanvasElement;
  /** Small preview for the page strip. */
  thumb: string;
  /** Larger preview of the result. */
  view: string;
}

let nextId = 0;

export function createPage(source: HTMLCanvasElement): ScanPage {
  return processPage({
    id: `page-${++nextId}`,
    source,
    corners: fullFrame(source),
    filter: 'enhance',
    result: source,
    thumb: '',
    view: '',
  });
}

/** Re-runs crop and filter for the page's current settings. */
export function processPage(page: ScanPage): ScanPage {
  const result = applyFilter(warpPerspective(page.source, page.corners), page.filter);
  return { ...page, result, thumb: previewDataUrl(result, 220), view: previewDataUrl(result, 1100) };
}

export function rotatePage(page: ScanPage, direction: 1 | -1): ScanPage {
  const source = rotateQuarter(page.source, direction);
  return processPage({ ...page, source, corners: fullFrame(source) });
}
