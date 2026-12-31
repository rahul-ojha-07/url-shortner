import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { lastValueFrom } from 'rxjs';

@Injectable({
    providedIn: 'root'
})
export class AppConfigService {
    private config: any = {};

    constructor(private http: HttpClient) { }

    /** Angular waits for this promise before components read the API origin or build share links. */
    loadConfig(): Promise<void> {
        return lastValueFrom(this.http.get('/assets/config.json'))
            .then((config) => {
                this.config = config;
            });
    }

    get apiUrl(): string {
        return this.config.apiUrl;
    }
}
