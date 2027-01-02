import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { AppConfigService } from './app-config.service';

export interface ShortenRequest {
    url: string;
    customAlias?: string;
    expiresAt?: string;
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
    deviceCounts?: { device: string; total: number }[];
}

export interface UrlMapping {
    id: number;
    shortKey: string;
    destinationUrl: string;
    createdAt: string;
    clickCount: number;
    active: boolean;
    deleted: boolean;
    expiresAt: string | null;
}

export interface LinkPage {
    content: UrlMapping[];
    totalPages: number;
    totalElements: number;
}

export interface LinkQuery {
    page: number;
    size: number;
    search: string;
    sort: 'createdAt' | 'clickCount' | 'shortKey' | 'destinationUrl';
    direction: 'asc' | 'desc';
}

export type LinkChange = { url: string } | { active: boolean } | { deleted: boolean };

@Injectable({
    providedIn: 'root'
})
export class UrlShortenerService {

    constructor(private http: HttpClient, private configService: AppConfigService) { }

    /** Returns only the stored key. Build public links with the configured API origin and preserve key case. */
    shortenUrl(originalUrl: string, customAlias?: string, expiresAt?: string): Observable<ShortenResponse> {
        const payload: ShortenRequest = { url: originalUrl, customAlias, expiresAt };
        return this.http.post<ShortenResponse>(`${this.configService.apiUrl}/api/shorten`, payload);
    }

    getAnalytics(shortKey: string): Observable<AnalyticsResponse> {
        return this.http.get<AnalyticsResponse>(`${this.configService.apiUrl}/api/analytics/${shortKey}`);
    }

    getMyUrls(query: LinkQuery): Observable<LinkPage> {
        return this.http.get<LinkPage>(`${this.configService.apiUrl}/api/my-urls`, { params: { ...query } });
    }

    updateLink(shortKey: string, change: LinkChange): Observable<void> {
        return this.http.patch<void>(`${this.configService.apiUrl}/api/my-urls/${encodeURIComponent(shortKey)}`, change);
    }
}
