import { Component, Input } from '@angular/core';

@Component({
  selector: 'app-share-link',
  standalone: true,
  template: `
    <div class="flex flex-wrap items-center gap-2">
      <button type="button" class="btn-secondary" (click)="copy(manual)">Copy</button>
      <button type="button" class="btn-secondary" (click)="download()">QR PNG</button>
    </div>
    <span role="status" class="block text-sm">{{ message }}</span>
    <input #manual [hidden]="!failed" readonly aria-label="Short URL for manual copy"
      class="input-field px-3" [value]="url" (focus)="manual.select()">
  `
})
export class ShareLinkComponent {
  @Input({ required: true }) url = '';
  message = '';
  failed = false;

  async copy(manual: HTMLInputElement) {
    this.message = '';
    try {
      await navigator.clipboard.writeText(this.url);
      this.failed = false;
      this.message = 'Copied ' + this.url;
    } catch {
      this.failed = true;
      this.message = 'Copy unavailable. Press Ctrl+C or Command+C to copy the selected URL.';
      manual.hidden = false;
      manual.focus();
      manual.select();
    }
  }

  async download() {
    try {
      const { default: qrcode } = await import('qrcode-generator');
      const qr = qrcode(0, 'M');
      qr.addData(this.url);
      qr.make();
      const canvas = document.createElement('canvas');
      const scale = 10;
      const size = qr.getModuleCount();
      canvas.width = canvas.height = (size + 8) * scale;
      const ctx = canvas.getContext('2d')!;
      ctx.fillStyle = 'white';
      ctx.fillRect(0, 0, canvas.width, canvas.height);
      ctx.fillStyle = 'black';
      // Leave a quiet zone four modules wide on every edge.
      for (let row = 0; row < size; row++) {
        for (let col = 0; col < size; col++) {
          if (qr.isDark(row, col)) ctx.fillRect((col + 4) * scale, (row + 4) * scale, scale, scale);
        }
      }
      const link = document.createElement('a');
      link.download = this.url.split('/').pop() + '.png';
      link.href = canvas.toDataURL('image/png');
      link.click();
    } catch {
      this.message = 'Unable to create QR code. Try copying the link instead.';
    }
  }
}
