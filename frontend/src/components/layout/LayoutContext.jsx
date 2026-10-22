import { createContext, useContext } from 'react';

/**
 * Shared layout outlet: pages publish header extras (e.g. the course-player
 * slot panel) without prop-drilling through the route tree.
 *
 * Lives in its own module because Fast Refresh requires files to export only
 * components (react-refresh/only-export-components) — keeping the context
 * beside AppLayout would flag that file.
 */
export const LayoutContext = createContext(null);
export const useLayout = () => useContext(LayoutContext);
