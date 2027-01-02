import { ShortenerIntroComponent } from './shortener-intro.component';
import { IconComponent } from '../../icon.component';
import { ShareLinkComponent } from '../share-link.component';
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
  imports: [IconComponent, ShortenerIntroComponent, ShareLinkComponent, CommonModule, FormsModule],
  templateUrl: './home.component.html',
  styleUrls: ['./home.component.css']
})
export class HomeComponent {
  showExpiration = false;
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

  async paste(input: HTMLInputElement) {
    this.error = '';
    try {
      this.originalUrl = (await navigator.clipboard.readText()).trim();
    } catch {
      this.error = 'Paste the URL into the field using Ctrl+V or Command+V.';
    }
    input.focus();
  }

  shortenUrl(expiration?: HTMLInputElement) {
    if (this.loading) return;
    this.error = '';
    this.shortUrl = '';

    const expiresAt = expiration?.value ? new Date(expiration.value) : undefined;
    if (expiration?.validity.badInput || (expiresAt && !(expiresAt.getTime() > Date.now()))) {
      this.error = 'Choose a valid date and time in the future or clear the expiration.';
      return;
    }

    this.loading = true;
    this.urlService.shortenUrl(this.originalUrl, this.customAlias, expiresAt?.toISOString()).subscribe({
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
}
