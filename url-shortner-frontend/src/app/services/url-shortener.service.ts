import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { AppConfigService } from './app-config.service';

export interface ShortenRequest {
    url: string;
    customAlias?: string;
}

export interface ShortenResponse {
    shortKey: string;
}

export interface AnalyticsResponse {
    shortKey: string;
    destinationUrl: string;
    createdAt: string;
    clickCount: number;
    recentClicks: string[];
}

export interface UrlMapping {
    id: number;
    shortKey: string;
    destinationUrl: string;
    createdAt: string;
    clickCount: number;
}

@Injectable({
    providedIn: 'root'
})
export class UrlShortenerService {

    constructor(private http: HttpClient, private configService: AppConfigService) { }

    /** Returns only the stored key. Build public links with the configured API origin and preserve key case. */
    shortenUrl(originalUrl: string, customAlias?: string): Observable<ShortenResponse> {
        const payload: ShortenRequest = { url: originalUrl, customAlias };
        return this.http.post<ShortenResponse>(`${this.configService.apiUrl}/api/shorten`, payload);
    }

    getAnalytics(shortKey: string): Observable<AnalyticsResponse> {
        return this.http.get<AnalyticsResponse>(`${this.configService.apiUrl}/api/analytics/${shortKey}`);
    }

    getMyUrls(): Observable<UrlMapping[]> {
        return this.http.get<UrlMapping[]>(`${this.configService.apiUrl}/api/my-urls`);
    }
}
