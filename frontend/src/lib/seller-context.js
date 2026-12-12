"use client";

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
} from "react";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth-context";

const SellerContext = createContext(null);
const SELECTED_SELLER_KEY = "nnl-marketplace.seller";

/**
 * User Service does not expose a "list my memberships" endpoint and
 * SellerResponse does not include ownerUserId. The only reliable way for the
 * frontend to discover which sellers the current user belongs to is to list
 * sellers and probe the active-membership endpoint for each one.
 */
async function mapLimit(items, limit, mapper) {
  const results = [];
  for (let index = 0; index < items.length; index += limit) {
    const chunk = items.slice(index, index + limit);
    const settled = await Promise.allSettled(chunk.map(mapper));
    settled.forEach((result) => {
      results.push(result.status === "fulfilled" ? result.value : null);
    });
  }
  return results;
}

function readSelectedSellerId() {
  if (typeof window === "undefined") return null;
  try {
    return window.localStorage.getItem(SELECTED_SELLER_KEY);
  } catch {
    return null;
  }
}

export function SellerProvider({ children }) {
  const { session, ready } = useAuth();
  const [state, setState] = useState({
    loading: true,
    error: "",
    sellers: [],
    seller: null,
  });

  const load = useCallback(async () => {
    const userId = session?.userId;
    if (!userId) {
      setState({ loading: false, error: "", sellers: [], seller: null });
      return;
    }

    setState((previous) => ({ ...previous, loading: true, error: "" }));
    try {
      const page = await api.user.get("/sellers?size=200&sort=createdAt,desc");
      const candidates = page?.content || [];
      const membership = await mapLimit(candidates, 6, async (seller) => {
        try {
          const active = await api.user.get(
            `/sellers/${seller.id}/members/${userId}/active`,
          );
          return active ? seller : null;
        } catch {
          return null;
        }
      });
      const mine = membership.filter(Boolean);
      const storedId = readSelectedSellerId();
      const seller =
        mine.find((item) => item.id === storedId) || mine[0] || null;
      setState({ loading: false, error: "", sellers: mine, seller });
    } catch (error) {
      setState({
        loading: false,
        error:
          error?.message ||
          "Không tải được danh sách nhà bán của tài khoản này.",
        sellers: [],
        seller: null,
      });
    }
  }, [session?.userId]);

  useEffect(() => {
    if (!ready) return;
    load();
  }, [ready, load]);

  const selectSeller = useCallback((sellerId) => {
    setState((previous) => {
      const next = previous.sellers.find((item) => item.id === sellerId);
      if (!next) return previous;
      try {
        window.localStorage.setItem(SELECTED_SELLER_KEY, next.id);
      } catch {
        // Ignore storage errors in private browsing modes.
      }
      return { ...previous, seller: next };
    });
  }, []);

  const value = useMemo(
    () => ({
      loading: state.loading,
      error: state.error,
      sellers: state.sellers,
      seller: state.seller,
      sellerId: state.seller?.id || null,
      refresh: load,
      selectSeller,
    }),
    [state, load, selectSeller],
  );

  return (
    <SellerContext.Provider value={value}>{children}</SellerContext.Provider>
  );
}

export function useSeller() {
  const context = useContext(SellerContext);
  if (!context) {
    throw new Error("useSeller must be used inside SellerProvider");
  }
  return context;
}
