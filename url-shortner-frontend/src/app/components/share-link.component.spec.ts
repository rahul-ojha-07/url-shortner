import { TestBed } from '@angular/core/testing';
import jsQR from 'jsqr';
import { ShareLinkComponent } from './share-link.component';

describe('Sharing a short link', () => {
  const url = 'https://links.example.org:8443/AbC_1';
  function setup() {
    const fixture = TestBed.createComponent(ShareLinkComponent);
    fixture.componentRef.setInput('url', url);
    fixture.detectChanges();
    const view: HTMLElement = fixture.nativeElement;
    const copy = view.querySelector('button')!;
    copy.focus();
    expect(document.activeElement).toBe(copy);
    return { fixture, view, copy };
  }

  it('selects a keyboard-accessible manual fallback when permission is denied', async () => {
    spyOn(navigator.clipboard, 'writeText').and.rejectWith(new Error('Denied'));
    const { fixture, view, copy } = setup();
    copy.click();
    await fixture.whenStable();
    fixture.detectChanges();
    const input = view.querySelector('input')!;
    expect(document.activeElement).toBe(input);
    expect(input.value.slice(input.selectionStart!, input.selectionEnd!)).toBe(url);
    expect(view.querySelector('[role=status]')?.textContent).toContain('Ctrl+C');
  });

  it('scans the downloadable PNG back to the exact copied URL', async () => {
    const clipboard = spyOn(navigator.clipboard, 'writeText').and.resolveTo();
    const { fixture, view, copy } = setup();
    copy.click();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(clipboard).toHaveBeenCalledOnceWith(url);
    expect(view.querySelector('[role=status]')?.textContent).toContain('Copied');
    const click = spyOn(HTMLAnchorElement.prototype, 'click');
    await fixture.componentInstance.download();
    const file = click.calls.mostRecent().object as HTMLAnchorElement;
    expect(file.download).toBe('AbC_1.png');
    expect(file.href).toMatch(/^data:image\/png/);
    const image = new Image();
    image.src = file.href;
    await image.decode();
    const canvas = document.createElement('canvas');
    canvas.width = canvas.height = image.width;
    const ctx = canvas.getContext('2d')!;
    ctx.drawImage(image, 0, 0);
    const pixels = ctx.getImageData(0, 0, image.width, image.height);
    expect(jsQR(pixels.data, pixels.width, pixels.height)?.data).toBe(url);
  });
});
