import { useEffect } from 'react';
import { Link, NavLink, Outlet, useLocation } from 'react-router';
import { useAuth } from '../auth/AuthContext';

export default function Layout() {
  const { isAuthenticated, signOut } = useAuth();
  const { pathname } = useLocation();

  // A new page starts at its top rather than where the previous page was scrolled to.
  useEffect(() => {
    window.scrollTo(0, 0);
  }, [pathname]);

  return (
    <>
      <header className="header">
        <Link to="/" className="brand">
          <span className="brand-mark" aria-hidden="true">+</span>
          Smart Health
        </Link>
        {isAuthenticated
          ? (
            <>
              <nav className="nav" aria-label="Main">
                <NavLink to="/appointments" className="nav-link">Appointments</NavLink>
                <NavLink to="/doctors" className="nav-link">Find a doctor</NavLink>
                <NavLink to="/visits" className="nav-link">Medical history</NavLink>
                <NavLink to="/feedback" className="nav-link">My feedback</NavLink>
                <NavLink to="/profile" className="nav-link">Profile</NavLink>
              </nav>
              <button type="button" className="button button-secondary" onClick={signOut}>
                Sign out
              </button>
            </>
          )
          : (
            <div className="actions">
              <Link to="/sign-in" className="button button-ghost">Sign in</Link>
              <Link to="/sign-up" className="button">Sign up</Link>
            </div>
          )}
      </header>
      <main className={pathname === '/' ? 'main main-wide' : 'main'}>
        <Outlet />
      </main>
      <footer className="footer">
        <span>© {new Date().getFullYear()} Smart Health</span>
        <span>Care from trusted doctors</span>
      </footer>
    </>
  );
}
