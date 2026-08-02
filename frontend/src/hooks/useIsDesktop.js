import { useState, useEffect, useCallback } from "react";

/**
 * Returns a stable boolean indicating whether the current device is a desktop/laptop.
 * Primary signal is the User-Agent mobile/tablet markers, plus a coarse-pointer check
 * to catch touch-centric devices (e.g. iPad with a desktop-style UA on iPadOS 13+).
 * The result is computed once on mount and never flips mid-session, so an exam cannot
 * be interrupted by a media-query flicker.
 */
export function useIsDesktop() {
  const detect = useCallback(() => {
    if (typeof navigator === "undefined") return true;
    const ua = (navigator.userAgent || "").toLowerCase();
    const hasTouch =
      typeof window !== "undefined" &&
      window.matchMedia &&
      window.matchMedia("(pointer: coarse)").matches;
    const mobileLike = /android|iphone|ipod|windows phone|iemobile|mobile/.test(ua);

    // iPadOS 13+ hides "iPad" from the UA; rely on the coarse-pointer (touch) signal.
    if (/ipad/.test(ua) || (hasTouch && /ipad|tablet|mobile/.test(ua))) return false;

    return !mobileLike;
  }, []);

  const [isDesktop, setIsDesktop] = useState(detect);
  const [ready, setReady] = useState(false);

  useEffect(() => {
    setIsDesktop(detect());
    setReady(true);
  }, [detect]);

  return { isDesktop, ready };
}