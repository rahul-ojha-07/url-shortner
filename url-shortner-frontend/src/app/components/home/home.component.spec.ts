import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HomeComponent } from './home.component';
import { UrlShortenerService } from '../../services/url-shortener.service';
import { AppConfigService } from '../../services/app-config.service';
import { of, throwError } from 'rxjs';
import { FormsModule } from '@angular/forms';
import { CommonModule } from '@angular/common';

describe('HomeComponent', () => {
    let component: HomeComponent;
    let fixture: ComponentFixture<HomeComponent>;
    let mockUrlService: any;
    let mockConfigService: any;

    beforeEach(async () => {
        mockUrlService = jasmine.createSpyObj('UrlShortenerService', ['shortenUrl', 'getAnalytics']);
        mockConfigService = { apiUrl: 'http://test-api.com' };

        await TestBed.configureTestingModule({
            imports: [HomeComponent, FormsModule, CommonModule],
            providers: [
                { provide: UrlShortenerService, useValue: mockUrlService },
                { provide: AppConfigService, useValue: mockConfigService }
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
        mockUrlService.getAnalytics.and.returnValue(of({})); // Mock analytics call

        component.originalUrl = 'https://example.com';
        component.shorten();

        expect(component.loading).toBeFalse();
        expect(component.shortKey).toBe('abc1234');
        expect(component.shortUrl).toBe('http://test-api.com/abc1234');
        expect(mockUrlService.shortenUrl).toHaveBeenCalledWith('https://example.com');
    });

    it('should handle shorten error', () => {
        mockUrlService.shortenUrl.and.returnValue(throwError(() => new Error('Error')));

        component.originalUrl = 'https://example.com';
        component.shorten();

        expect(component.loading).toBeFalse();
        expect(component.error).toBe('Failed to shorten URL. Please try again.');
    });

    it('should fetch analytics', () => {
        const mockAnalytics = { clickCount: 5 };
        mockUrlService.getAnalytics.and.returnValue(of(mockAnalytics));

        component.shortKey = 'abc1234';
        component.fetchAnalytics();

        expect(component.analytics).toEqual(mockAnalytics as any);
    });
});
