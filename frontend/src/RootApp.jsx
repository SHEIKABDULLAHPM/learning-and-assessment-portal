import React from 'react';
import App from './App.jsx';
import { GoogleOAuthProvider } from '@react-oauth/google';

const GOOGLE_CLIENT_ID = import.meta.env.VITE_GOOGLE_CLIENT_ID;
const GOOGLE_LOGIN_FLAG = String(import.meta.env.VITE_ENABLE_GOOGLE_LOGIN ?? '').trim().toLowerCase();
const GOOGLE_LOGIN_ENABLED = Boolean(GOOGLE_CLIENT_ID) && GOOGLE_LOGIN_FLAG !== 'false';

const RootApp = () => {
  if (!GOOGLE_LOGIN_ENABLED || !GOOGLE_CLIENT_ID) {
    return <App />;
  }

  return (
    <GoogleOAuthProvider clientId={GOOGLE_CLIENT_ID}>
      <App />
    </GoogleOAuthProvider>
  );
};

export default RootApp;