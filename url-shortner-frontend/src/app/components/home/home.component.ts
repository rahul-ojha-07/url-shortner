import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { apiErrorMessage } from '../../services/api-error';
import { FormsModule } from '@angular/forms';
import { UrlShortenerService } from '../../services/url-shortener.service';
import { AuthService } from '../../services/auth.service';
import { AppConfigService } from '../../services/app-config.service';
import { Observable } from 'rxjs';

@Component({
  selector: 'app-home',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './home.component.html',
  styleUrls: ['./home.component.css']
})
export class HomeComponent {
  originalUrl: string = '';
  customAlias: string = '';
  shortUrl: string = '';
  error: string = '';
  loading: boolean = false;
  isLoggedIn$: Observable<boolean>;

  constructor(
    private urlService: UrlShortenerService,
    private configService: AppConfigService,
    private authService: AuthService
  ) {
    this.isLoggedIn$ = this.authService.isLoggedIn$;
  }

  shortenUrl() {
    this.loading = true;
    this.error = '';
    this.shortUrl = '';

    this.urlService.shortenUrl(this.originalUrl, this.customAlias).subscribe({
      next: (response) => {
        this.shortUrl = `${this.configService.apiUrl}/${response.shortKey}`;
        this.loading = false;
      },
      error: (err) => {
        this.error = apiErrorMessage(err, 'Failed to shorten URL. Please try again.');
        this.loading = false;
      }
    });
  }

  copyToClipboard() {
    navigator.clipboard.writeText(this.shortUrl).then(() => {
      alert('Copied to clipboard!');
    });
  }
}
