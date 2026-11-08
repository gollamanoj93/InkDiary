import { DecimalPipe } from '@angular/common';
import {
  ChangeDetectionStrategy, Component, computed, effect, ElementRef, input, linkedSignal, output, viewChild,
} from '@angular/core';
import { Point, SCAN_FILTERS, ScanFilter } from '../../../core/scan/image-processing';
import { Icon } from '../../../shared/icon/icon';
import { ScanPage } from './scan-page';

const CORNER_NAMES = ['top-left', 'top-right', 'bottom-right', 'bottom-left'];

/**
 * Crop and clean up one page: drag the four corners onto the page's edges (or use arrow keys on a
 * focused corner), pick a filter, rotate. The straightened result is shown alongside.
 */
@Component({
  selector: 'app-scan-page-editor',
  imports: [DecimalPipe, Icon],
  templateUrl: './scan-page-editor.html',
  styleUrl: './scan-page-editor.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ScanPageEditor {
  readonly page = input.required<ScanPage>();
  readonly cornersChange = output<Point[]>();
  readonly filterChange = output<ScanFilter>();
  readonly rotate = output<1 | -1>();
  readonly resetCrop = output<void>();

  private readonly view = viewChild.required<ElementRef<HTMLCanvasElement>>('view');
  private dragging: number | null = null;

  protected readonly filters = SCAN_FILTERS;
  protected readonly cornerNames = CORNER_NAMES;
  /** Corners while dragging; committed to the page when the drag ends. */
  protected readonly draft = linkedSignal(() => this.page().corners);
  protected readonly width = computed(() => this.page().source.width);
  protected readonly height = computed(() => this.page().source.height);
  protected readonly polygon = computed(() => this.draft().map((p) => `${p.x},${p.y}`).join(' '));
  protected readonly handleRadius = computed(() => Math.max(this.width(), this.height()) / 42);

  constructor() {
    effect(() => {
      const source = this.page().source;
      const canvas = this.view().nativeElement;
      canvas.width = source.width;
      canvas.height = source.height;
      canvas.getContext('2d')?.drawImage(source, 0, 0);
    });
  }

  protected startDrag(index: number, event: PointerEvent): void {
    event.preventDefault();
    (event.target as Element).setPointerCapture(event.pointerId);
    this.dragging = index;
  }

  protected drag(event: PointerEvent, svg: Element): void {
    if (this.dragging === null) return;
    const matrix = (svg as SVGGraphicsElement).getScreenCTM();
    if (!matrix) return;
    const point = new DOMPoint(event.clientX, event.clientY).matrixTransform(matrix.inverse());
    this.moveCorner(this.dragging, point.x, point.y);
  }

  protected endDrag(): void {
    if (this.dragging === null) return;
    this.dragging = null;
    this.cornersChange.emit(this.draft());
  }

  /** Arrow keys move the focused corner by 1% of the image (10% with Shift). */
  protected nudge(index: number, event: KeyboardEvent): void {
    const step = (event.shiftKey ? 0.1 : 0.01) * Math.max(this.width(), this.height());
    const delta: Record<string, [number, number]> = {
      ArrowLeft: [-step, 0], ArrowRight: [step, 0], ArrowUp: [0, -step], ArrowDown: [0, step],
    };
    const move = delta[event.key];
    if (!move) return;
    event.preventDefault();
    const corner = this.draft()[index];
    this.moveCorner(index, corner.x + move[0], corner.y + move[1]);
    this.cornersChange.emit(this.draft());
  }

  private moveCorner(index: number, x: number, y: number): void {
    const clamped = { x: Math.min(this.width(), Math.max(0, x)), y: Math.min(this.height(), Math.max(0, y)) };
    this.draft.update((corners) => corners.map((p, i) => (i === index ? clamped : p)));
  }
}
