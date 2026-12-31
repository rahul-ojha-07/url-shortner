import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { apiErrorMessage } from '../../services/api-error';
import { RouterLink } from '@angular/router';
import { UrlShortenerService, UrlMapping } from '../../services/url-shortener.service';
import { AppConfigService } from '../../services/app-config.service';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.css'
})
export class DashboardComponent implements OnInit {
  urls: UrlMapping[] = [];
  loading = true;
  error = '';
  apiUrl = '';

  constructor(
    private urlService: UrlShortenerService,
    private configService: AppConfigService
  ) {
    this.apiUrl = this.configService.apiUrl;
  }

  ngOnInit() {
    this.loadUrls();
  }

  loadUrls() {
    this.loading = true;
    this.urlService.getMyUrls().subscribe({
      next: (data) => {
        this.urls = data;
        this.loading = false;
      },
      error: (err) => {
        this.error = apiErrorMessage(err, 'Failed to load your URLs. Please try again.');
        this.loading = false;
      }
    });
  }

  copyToClipboard(shortKey: string) {
    const fullUrl = `${this.apiUrl}/${shortKey}`;
    navigator.clipboard.writeText(fullUrl).then(() => {
      // Optional: Show toast
    });
  }
}
