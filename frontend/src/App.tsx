import { BrowserRouter, Routes, Route } from 'react-router-dom';
import { AuthProvider } from './context/AuthContext';
import HomePage from './pages/HomePage';
import LandingPage from './pages/LandingPage';
import MoviePage from './pages/MoviePage';
import MovieDetailPage from './pages/MovieDetailPage';
import SearchPage from './pages/SearchPage';
import LoginPage from './pages/LoginPage';
import RegisterPage from './pages/RegisterPage';
import StyleguidePage from './pages/StyleguidePage';
import NotFoundPage from './pages/NotFoundPage';
import MyReviewsPage from './pages/MyReviewsPage';
import ProfilePage, { MyProfileRedirect } from './pages/ProfilePage';
import SettingsPage from './pages/SettingsPage';
import WrappedPage from './pages/WrappedPage';
import CharacterMatchPage from './pages/CharacterMatchPage';
import MovieNightPage from './pages/MovieNightPage';
import { AppearanceSync } from './components/settings/AppearanceSync';
import { ProtectedRoute } from './components/auth/ProtectedRoute';
import { GuestRoute } from './components/auth/GuestRoute';

function App() {
  return (
    <AuthProvider>
      {/* Inside AuthProvider (it needs to know who is signed in), around everything else so the
          appearance and reduce-motion settings reach every page. */}
      <AppearanceSync>
      <BrowserRouter>
        <Routes>
          <Route path="/" element={<HomePage />} />
          <Route path="/about" element={<LandingPage />} />
          {/* Public: browsing the catalog needs no account; ranking a film will. */}
          <Route path="/movies" element={<MoviePage />} />
          {/* Public too: a film page only reads. Viewing never stores the film; reviewing does. */}
          <Route path="/movies/:tmdbId" element={<MovieDetailPage />} />
          {/* Public: searching only reads TMDB through the backend's cache. */}
          <Route path="/search" element={<SearchPage />} />
          <Route path="/styleguide" element={<StyleguidePage />} />
          {/* Signed-out only: a signed-in user is sent on instead of seeing these */}
          <Route element={<GuestRoute />}>
            <Route path="/login" element={<LoginPage />} />
            <Route path="/register" element={<RegisterPage />} />
          </Route>
          {/* Pages that need a signed-in user go inside, e.g.
              <Route path="/watchlist" element={<WatchlistPage />} /> */}
          <Route element={<ProtectedRoute />}>
            {/* Private: the member's own reviews ("Your reviews" in the profile menu). */}
            <Route path="/reviews" element={<MyReviewsPage />} />
            {/* Signed-in only: any member's profile, by username. /profile is "mine". */}
            <Route path="/u/:username" element={<ProfilePage />} />
            <Route path="/profile" element={<MyProfileRedirect />} />
            {/* Signed-in only: the member's own settings, one URL per section. /settings picks the
                first (SettingsPage redirects anything unknown to /settings/account). */}
            <Route path="/settings" element={<SettingsPage />} />
            <Route path="/settings/:tab" element={<SettingsPage />} />
            {/* Signed-in only: the AI features read the member's own ranked list (and the API
                refuses without a token). */}
            <Route path="/wrapped" element={<WrappedPage />} />
            <Route path="/character-match" element={<CharacterMatchPage />} />
            <Route path="/movie-night" element={<MovieNightPage />} />
          </Route>
          {/* Catch-all: React Router ranks routes by specificity, so "*" only wins when nothing else matches */}
          <Route path="*" element={<NotFoundPage />} />
        </Routes>
      </BrowserRouter>
      </AppearanceSync>
    </AuthProvider>
  );
}

export default App;
