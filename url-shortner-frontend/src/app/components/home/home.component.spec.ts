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
                { provide: UrlShortenerService, useValue: mockUrlService },
                { provide: AppConfigService, useValue: { apiUrl: 'http://test-api.com' } },
                { provide: AuthService, useValue: { isLoggedIn$: of(true) } }
            ]
        }).compileComponents();

        fixture = TestBed.createComponent(HomeComponent);
        component = fixture.componentInstance;
        fixture.detectChanges();
    });

    it('should create', () => {
        expect(component).toBeTruthy();
    });

    it('should shorten URL successfully', () => {
        const mockResponse = { shortKey: 'abc1234' };
        mockUrlService.shortenUrl.and.returnValue(of(mockResponse));

        component.originalUrl = 'https://example.com';
        component.shortenUrl();

        expect(component.loading).toBeFalse();
        expect(component.shortUrl).toBe('http://test-api.com/abc1234');
        expect(mockUrlService.shortenUrl).toHaveBeenCalledWith('https://example.com', '');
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
        expect(mockUrlService.shortenUrl).toHaveBeenCalledWith(component.originalUrl, 'custom');
        expect(component.shortUrl).toBe('http://test-api.com/custom');
    });
});
