import {
  AfterViewInit, ChangeDetectionStrategy, Component, ElementRef, input, OnDestroy, output, signal, viewChild,
} from '@angular/core';
import { captureVideoFrame } from '../../../core/scan/image-processing';

function cameraError(error: unknown): string {
  const name = error instanceof DOMException ? error.name : '';
  if (name === 'NotAllowedError' || name === 'SecurityError') {
    return 'Camera access was blocked. Allow the camera for this site in your browser’s settings, or upload photos instead.';
  }
  if (name === 'NotFoundError' || name === 'OverconstrainedError') return 'No camera was found on this device. Upload photos instead.';
  if (name === 'NotReadableError') return 'The camera is being used by another app. Close it and try again.';
  return 'The camera couldn’t be started. Upload photos instead.';
}

/** Live camera view. Each press of Capture adds the current frame as a page. */
@Component({
  selector: 'app-scan-camera',

  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="frame" [class.flash]="flash()">
      <video #video autoplay playsinline muted [hidden]="status() !== 'ready'"></video>
      @if (status() === 'starting') {
        <p class="msg">Starting the camera…</p>
      }
      @if (status() === 'error') {
        <p class="msg err" role="alert">{{ error() }}</p>
      }
      <span class="guide" aria-hidden="true"></span>
    </div>
    <div class="bar">
      <button class="btn" type="button" (click)="closed.emit()">Close camera</button>
      <button class="shutter" type="button" (click)="capture()" [disabled]="status() !== 'ready'" aria-label="Capture page">
        <span></span>
      </button>
      <span class="count" aria-live="polite">{{ pageCount() }} {{ pageCount() === 1 ? 'page' : 'pages' }}</span>
    </div>
  `,
  styles: `
    :host { display: flex; flex-direction: column; gap: 12px; }
    .frame {
      position: relative;
      display: grid;
      place-items: center;
      min-height: 280px;
      max-height: 68vh;
      overflow: hidden;
      border-radius: 14px;
      background: #0b0d12;
      transition: filter 0.15s;
    }
    .frame.flash { filter: brightness(2.2); }
    video { width: 100%; max-height: 68vh; object-fit: contain; display: block; }
    .guide {
      position: absolute;
      inset: 8% 14%;
      border: 2px dashed rgba(255, 255, 255, 0.55);
      border-radius: 8px;
      pointer-events: none;
    }
    .msg { color: #e5e8f0; padding: 24px; text-align: center; max-width: 46ch; }
    .msg.err { color: #ffb4c0; }
    .bar { display: grid; grid-template-columns: 1fr auto 1fr; align-items: center; gap: 12px; }
    .count { justify-self: end; color: var(--muted); font-weight: 600; }
    .shutter {
      width: 64px; height: 64px; border-radius: 50%;
      border: 4px solid var(--accent); background: var(--sheet);
      display: grid; place-items: center;
    }
    .shutter span { width: 46px; height: 46px; border-radius: 50%; background: var(--accent); }
    .shutter:disabled { opacity: 0.4; cursor: not-allowed; }
    .shutter:active span { transform: scale(0.92); }
    @media (prefers-reduced-motion: reduce) { .frame { transition: none; } }
  `,
})
export class ScanCamera implements AfterViewInit, OnDestroy {
  readonly pageCount = input(0);
  readonly captured = output<HTMLCanvasElement>();
  readonly closed = output<void>();

  private readonly video = viewChild.required<ElementRef<HTMLVideoElement>>('video');
  private stream: MediaStream | null = null;

  protected readonly status = signal<'starting' | 'ready' | 'error'>('starting');
  protected readonly error = signal('');
  protected readonly flash = signal(false);

  async ngAfterViewInit(): Promise<void> {
    if (!navigator.mediaDevices?.getUserMedia) {
      this.fail('This browser can’t use the camera here. Upload photos instead.');
      return;
    }
    try {
      this.stream = await navigator.mediaDevices.getUserMedia({
        audio: false,
        video: { facingMode: { ideal: 'environment' }, width: { ideal: 2560 }, height: { ideal: 1440 } },
      });
      const video = this.video().nativeElement;
      video.srcObject = this.stream;
      await video.play();
      this.status.set('ready');
    } catch (error) {
      this.fail(cameraError(error));
    }
  }

  ngOnDestroy(): void {
    this.stream?.getTracks().forEach((track) => track.stop());
    this.stream = null;
  }

  protected capture(): void {
    const video = this.video().nativeElement;
    if (!video.videoWidth) return;
    this.captured.emit(captureVideoFrame(video));
    this.flash.set(true);
    setTimeout(() => this.flash.set(false), 150);
  }

  private fail(message: string): void {
    this.status.set('error');
    this.error.set(message);
  }
}
