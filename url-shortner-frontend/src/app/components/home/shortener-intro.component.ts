import { Component, Input } from '@angular/core';
import { NgIf } from '@angular/common';
import { RouterLink } from '@angular/router';
import { IconComponent } from '../../icon.component';

@Component({
  selector: 'app-shortener-intro',
  standalone: true,
  imports: [NgIf, RouterLink, IconComponent],
  templateUrl: './shortener-intro.component.html',
  styleUrl: './shortener-intro.component.css'
})
export class ShortenerIntroComponent {
  @Input() guest = false;
}
