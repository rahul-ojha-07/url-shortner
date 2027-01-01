import { TestBed } from '@angular/core/testing';
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { UrlShortenerService } from './url-shortener.service';
import { AppConfigService } from './app-config.service';

describe('UrlShortenerService', () => {
    let service: UrlShortenerService;
    let httpMock: HttpTestingController;

    const mockConfigService = {
        apiUrl: 'http://test-api.com'
    };

    beforeEach(() => {
        TestBed.configureTestingModule({
            imports: [HttpClientTestingModule],
            providers: [
                UrlShortenerService,
                { provide: AppConfigService, useValue: mockConfigService }
            ]
        });
        service = TestBed.inject(UrlShortenerService);
        httpMock = TestBed.inject(HttpTestingController);
    });

    afterEach(() => {
        httpMock.verify();
    });

    it('should be created', () => {
        expect(service).toBeTruthy();
    });

    it('should shorten URL', () => {
        const mockResponse = { shortKey: 'abc1234' };
        const originalUrl = 'https://example.com';

        service.shortenUrl(originalUrl).subscribe(response => {
            expect(response.shortKey).toEqual('abc1234');
        });

        const req = httpMock.expectOne('http://test-api.com/api/shorten');
        expect(req.request.method).toBe('POST');
        expect(req.request.serializeBody()).toEqual(JSON.stringify({ url: originalUrl }));
        req.flush(mockResponse);
    });

    it('includes the optional UTC expiration on creation', () => {
        const expiresAt = '2030-01-01T00:00:00.000Z';
        service.shortenUrl('https://example.org', 'event', expiresAt).subscribe();
        const req = httpMock.expectOne('http://test-api.com/api/shorten');
        expect(req.request.body).toEqual({ url: 'https://example.org', customAlias: 'event', expiresAt });
        req.flush({ shortKey: 'event' });
    });

    it('should get analytics', () => {
        const mockAnalytics = {
            shortKey: 'abc1234',
            destinationUrl: 'https://example.com',
            createdAt: '2023-01-01',
            clickCount: 10,
            recentClicks: []
        };
        const shortKey = 'abc1234';

        service.getAnalytics(shortKey).subscribe(response => {
            expect(response).toEqual(mockAnalytics);
        });

        const req = httpMock.expectOne(`http://test-api.com/api/analytics/${shortKey}`);
        expect(req.request.method).toBe('GET');
        req.flush(mockAnalytics);
    });
});
