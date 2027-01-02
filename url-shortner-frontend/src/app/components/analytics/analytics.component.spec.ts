import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { of, throwError, Subject } from 'rxjs';
import { AnalyticsResponse, UrlShortenerService } from '../../services/url-shortener.service';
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

  it('shows device shares for lifetime traffic including unclassified and zero visits', () => {
    const fixture = TestBed.createComponent(AnalyticsComponent);
    const component = fixture.componentInstance;
    const empty = { shortKey: 'a', clickCount: 0, destinationUrl: 'https://example.org', createdAt: '', recentClicks: [] };
    service.getAnalytics.and.returnValues(of({ ...empty, clickCount: 8, deviceCounts: [
      { device: 'DESKTOP', total: 2 }, { device: 'MOBILE', total: 4 }, { device: 'TABLET', total: 1 },
      { device: 'UNKNOWN', total: 1 }
    ] }), of(empty));
    component.shortKey = 'a';
    component.lookupAnalytics();
    fixture.detectChanges();
    expect(component.devices.map(row => row.percent)).toEqual([50, 25, 12.5, 12.5]);
    expect(fixture.nativeElement.textContent).toContain('12.5%');
    component.lookupAnalytics();
    expect(component.devices.map(row => row.percent)).toEqual([0, 0, 0, 0]);
  });

  for (const outcome of ['success', 'empty', 'error']) {
    it('replaces loading cards on ' + outcome, () => {
      const pending = new Subject<AnalyticsResponse>();
      service.getAnalytics.and.returnValue(pending);
      const fixture = TestBed.createComponent(AnalyticsComponent);
      fixture.componentInstance.shortKey = 'abc';
      fixture.componentInstance.lookupAnalytics();
      fixture.detectChanges();
      const view: HTMLElement = fixture.nativeElement;
      expect(view.querySelector('[aria-busy=true] .skeleton')).toBeTruthy();
      if (outcome === 'error') pending.error({ status: 500 });
      else pending.next({ shortKey: 'abc', destinationUrl: 'https://example.org', createdAt: '',
        clickCount: outcome === 'empty' ? 0 : 1, recentClicks: outcome === 'empty' ? [] : ['2026-01-01'] });
      fixture.detectChanges();
      expect(view.querySelector('.skeleton')).toBeNull();
      expect(view.textContent).toContain(outcome === 'error' ? 'Unable to load' :
        outcome === 'empty' ? 'No activity' : 'Click recorded');
    });
  }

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
