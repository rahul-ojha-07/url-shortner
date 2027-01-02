import { TestBed } from '@angular/core/testing';
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { AppConfigService } from './app-config.service';
import { UrlShortenerService } from './url-shortener.service';

describe('Deployment settings', () => {
  for (const origin of ['https://links.example.org', 'http://localhost:8181']) {
    it('uses the served origin for API calls at ' + origin, async () => {
      TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
      const http = TestBed.inject(HttpTestingController);
      const config = TestBed.inject(AppConfigService);
      const loaded = config.loadConfig();
      http.expectOne('/assets/config.json').flush({ apiUrl: origin });
      await loaded;
      TestBed.inject(UrlShortenerService).getAnalytics('AbC').subscribe();
      http.expectOne(origin + '/api/analytics/AbC').flush({});
      http.verify();
    });
  }
});
