import { provideRouter } from '@angular/router';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HomeComponent } from './home.component';
import { UrlShortenerService } from '../../services/url-shortener.service';
import { AppConfigService } from '../../services/app-config.service';
import { of, throwError } from 'rxjs';
import { AuthService } from '../../services/auth.service';

describe('HomeComponent', () => {
    let component: HomeComponent;
    let fixture: ComponentFixture<HomeComponent>;
    let mockUrlService: jasmine.SpyObj<UrlShortenerService>;

    beforeEach(async () => {
        mockUrlService = jasmine.createSpyObj('UrlShortenerService', ['shortenUrl']);

        await TestBed.configureTestingModule({
            imports: [HomeComponent],
            providers: [
                provideRouter([]),
                { provide: UrlShortenerService, useValue: mockUrlService },
                { provide: AppConfigService, useValue: { apiUrl: 'http://test-api.com' } },
                { provide: AuthService, useValue: { isLoggedIn$: of(true) } }
            ]
        }).compileComponents();

        fixture = TestBed.createComponent(HomeComponent);
        component = fixture.componentInstance;
        fixture.detectChanges();
    });

    it('focuses the URL field for manual paste after clipboard denial', async () => {
        spyOn(navigator.clipboard, 'readText').and.rejectWith(new Error('Denied'));
        fixture.nativeElement.querySelector('.paste').click();
        await fixture.whenStable();
        fixture.detectChanges();
        expect(document.activeElement).toBe(fixture.nativeElement.querySelector('input[type=url]'));
        expect(fixture.nativeElement.querySelector('[role=alert]').textContent).toContain('Ctrl+V');
    });

    it('should create', () => {
        expect(component).toBeTruthy();
    });

    it('shortens a URL when expiration is blank', () => {
        const mockResponse = { shortKey: 'abc1234' };
        mockUrlService.shortenUrl.and.returnValue(of(mockResponse));

        submitWithExpiration('');

        expect(component.loading).toBeFalse();
        expect(component.shortUrl).toBe('http://test-api.com/abc1234');
        expect(mockUrlService.shortenUrl).toHaveBeenCalledWith('https://example.com', '', undefined);
    });

    function submitWithExpiration(value: string) {
        const url = fixture.nativeElement.querySelector('input[type=url]');
        url.value = 'https://example.com';
        url.dispatchEvent(new Event('input'));
        if (value) fixture.nativeElement.querySelector('.expiry').click();
        fixture.detectChanges();
        const input = fixture.nativeElement.querySelector('input[type="datetime-local"]');
        input.value = value;
        input.dispatchEvent(new Event('input'));
        fixture.nativeElement.querySelector('button[type=submit]').click();
        fixture.detectChanges();
    }

    it('converts local expiration to UTC when shortening a link', () => {
        mockUrlService.shortenUrl.and.returnValue(of({ shortKey: 'custom' }));
        component.customAlias = 'custom';
        submitWithExpiration('2099-06-10T13:45');
        expect(mockUrlService.shortenUrl).toHaveBeenCalledOnceWith(
            component.originalUrl, 'custom', new Date(2099, 5, 10, 13, 45).toISOString()
        );
    });

    it('shows an error without sending a past expiration', () => {
        submitWithExpiration('2000-01-01T00:00');
        expect(mockUrlService.shortenUrl).not.toHaveBeenCalled();
        expect(component.loading).toBeFalse();
        expect(fixture.nativeElement.querySelector('[role="alert"]')?.textContent).toContain('future');
    });

    it('should handle shorten error', () => {
        mockUrlService.shortenUrl.and.returnValue(throwError(() => new Error('Error')));

        component.originalUrl = 'https://example.com';
        component.shortenUrl();

        expect(component.loading).toBeFalse();
        expect(component.error).toBe('Failed to shorten URL. Please try again.');
    });

    it('shows field instructions for conflicts', () => {
        mockUrlService.shortenUrl.and.returnValue(throwError(() => ({
            status: 409,
            error: { message: 'Conflict', fields: { customAlias: 'Choose another alias.' } }
        })));
        component.shortenUrl();
        fixture.detectChanges();
        expect(fixture.nativeElement.querySelector('[role="alert"]')?.textContent).toContain('Choose another alias.');
    });

    it('should submit the selected alias', () => {
        mockUrlService.shortenUrl.and.returnValue(of({ shortKey: 'custom' }));
        component.customAlias = 'custom';
        component.originalUrl = 'https://example.com';
        component.shortenUrl();
        expect(mockUrlService.shortenUrl).toHaveBeenCalledWith(component.originalUrl, 'custom', undefined);
        expect(component.shortUrl).toBe('http://test-api.com/custom');
    });
});
