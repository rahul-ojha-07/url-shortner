/** @type {import('tailwindcss').Config} */
module.exports = {
  content: ['./src/**/*.{html,ts}'],
  darkMode: 'class',
  theme: {
    extend: {
      colors: {
        brand: { 300: '#81eed1', 400: '#52cdb2', 500: '#11957e', 700: '#007567', 800: '#005e54' }
      }
    }
  }
};
