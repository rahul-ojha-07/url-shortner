import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { apiErrorMessage } from '../../services/api-error';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../services/auth.service';

@Component({
  selector: 'app-register',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './register.component.html',
  styleUrl: './register.component.css'
})
export class RegisterComponent {
  user = { username: '', email: '', password: '' };
  loading = false;
  error = '';

  constructor(private authService: AuthService, private router: Router) { }

  register() {
    this.loading = true;
    this.error = '';

    this.authService.register(this.user).subscribe({
      next: () => {
        this.router.navigate(['/']);
      },
      error: (err) => {
        this.error = apiErrorMessage(err, 'Registration failed. Try again.');
        this.loading = false;
      }
    });
  }
}
