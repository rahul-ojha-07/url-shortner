import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { of, throwError } from 'rxjs';
import { UrlShortenerService } from '../../services/url-shortener.service';
import { AnalyticsComponent } from './analytics.component';

describe('Analytics access', () => {
  const service = jasmine.createSpyObj<UrlShortenerService>('UrlShortenerService', ['getAnalytics']);

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [AnalyticsComponent],
      providers: [provideRouter([{ path: 'analytics', component: AnalyticsComponent }]),
        { provide: UrlShortenerService, useValue: service }]
    });
  });

  it('loads the selected link automatically and clears it for manual lookup', async () => {
    service.getAnalytics.calls.reset();
    service.getAnalytics.and.returnValue(of({
      shortKey: 'GUqrRhf', clickCount: 1, destinationUrl: 'https://example.org', createdAt: '', recentClicks: []
    }));
    const harness = await RouterTestingHarness.create();
    const component = await harness.navigateByUrl('/analytics?shortKey=GUqrRhf', AnalyticsComponent);
    expect(component.shortKey).toBe('GUqrRhf');
    expect(harness.routeNativeElement?.textContent).toContain('https://example.org');

    await harness.navigateByUrl('/analytics', AnalyticsComponent);
    expect(component.shortKey).toBe('');
    expect(component.analytics).toBeNull();
    expect(service.getAnalytics).toHaveBeenCalledOnceWith('GUqrRhf');
    component.shortKey = 'manual';
    service.getAnalytics.and.returnValue(of({
      shortKey: 'manual', clickCount: 0, destinationUrl: 'https://manual.example.org', createdAt: '', recentClicks: []
    }));
    harness.detectChanges();
    harness.routeNativeElement!.querySelector('button')!.click();
    harness.detectChanges();
    expect(service.getAnalytics).toHaveBeenCalledWith('manual');
    expect(harness.routeNativeElement?.textContent).toContain('https://manual.example.org');
  });

  for (const status of [401, 403, 404]) {
    it(`clears previous details and offers the right next step for ${status}`, () => {
      const fixture = TestBed.createComponent(AnalyticsComponent);
      const component = fixture.componentInstance;
      service.getAnalytics.and.returnValues(
        of({ shortKey: 'mine', clickCount: 1, destinationUrl: 'https://example.org', createdAt: '', recentClicks: [] }),
        throwError(() => ({ status }))
      );
      component.shortKey = 'mine';
      component.lookupAnalytics();
      fixture.detectChanges();
      expect(fixture.nativeElement.textContent).toContain('https://example.org');
      component.shortKey = 'other';
      component.lookupAnalytics();
      fixture.detectChanges();
      expect(fixture.nativeElement.textContent).not.toContain('https://example.org');
      const alert = fixture.nativeElement.querySelector('[role="alert"]');
      expect(alert?.textContent).toContain(status === 401 ? 'Sign in' : 'your own links');
      expect(!!alert?.querySelector('a[href="/login"]')).toBe(status === 401);
    });
  }
});
