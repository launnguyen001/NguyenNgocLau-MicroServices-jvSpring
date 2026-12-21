"use client";

import { useEffect, useRef, useState } from "react";
import { Alert, Button, Input } from "@/components/ui";

function first(...values) {
  return values.find((value) => typeof value === "string" && value.trim())?.trim() || "";
}

function readCoordinates(value) {
  if (value?.latitude == null || value?.longitude == null || value.latitude === "" || value.longitude === "") return null;
  const lat = Number(value.latitude);
  const lng = Number(value.longitude);
  return Number.isFinite(lat) && Number.isFinite(lng) ? { lat, lng } : null;
}

export function parseMapAddress(result) {
  const address = result?.address || {};
  const province = first(
    address.state,
    address.province,
    address.region,
    address.city,
    address.municipality,
  );
  const district = first(
    address.city_district,
    address.district,
    address.county,
    address.city,
  );
  const ward = first(
    address.ward,
    address.quarter,
    address.suburb,
    address.neighbourhood,
    address.city_block,
    address.village,
  );
  const street = [address.house_number, first(address.road, address.pedestrian, address.footway, address.residential)]
    .filter(Boolean)
    .join(" ");

  return {
    addressLine1: first(street, result?.name, address.hamlet),
    addressLine2: "",
    ward,
    district,
    city: province,
    region: province,
    postalCode: first(address.postcode),
    countryCode: first(address.country_code, "VN").toUpperCase(),
    latitude: result?.lat == null ? null : Number(result.lat),
    longitude: result?.lon == null ? null : Number(result.lon),
  };
}

export default function AddressMapPicker({ enabled, initialCoordinates, onAddressFound, onCoordinatesChange }) {
  const mapNode = useRef(null);
  const mapInstance = useRef(null);
  const markerInstance = useRef(null);
  const initialPointRef = useRef(null);
  const callbacks = useRef({ onAddressFound, onCoordinatesChange });
  const initialLatitude = initialCoordinates?.latitude;
  const initialLongitude = initialCoordinates?.longitude;
  const [query, setQuery] = useState("");
  const [results, setResults] = useState([]);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [coordinates, setCoordinates] = useState(null);

  useEffect(() => {
    callbacks.current = { onAddressFound, onCoordinatesChange };
  }, [onAddressFound, onCoordinatesChange]);

  useEffect(() => {
    if (!enabled) return;
    const point = readCoordinates({ latitude: initialLatitude, longitude: initialLongitude });
    initialPointRef.current = point;
    setCoordinates(point);
    setQuery("");
    setResults([]);
    setError("");
  }, [enabled, initialLatitude, initialLongitude]);

  useEffect(() => {
    if (!enabled || !mapNode.current) return;
    let disposed = false;
    let map;

    import("leaflet").then((L) => {
      if (disposed || !mapNode.current) return;
      const initialPoint = initialPointRef.current;
      const start = initialPoint || { lat: 16.0471, lng: 108.2068 };
      map = L.map(mapNode.current, { scrollWheelZoom: true }).setView(
        [start.lat, start.lng], initialPoint ? 15 : 5,
      );
      L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
        maxZoom: 19,
        attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
      }).addTo(map);
      const icon = L.divIcon({
        className: "seller-address-marker",
        html: '<span class="seller-address-marker-dot"></span>',
        iconSize: [24, 24],
        iconAnchor: [12, 12],
      });
      const putMarker = (point, notify = true) => {
        if (markerInstance.current) markerInstance.current.setLatLng(point);
        else {
          markerInstance.current = L.marker(point, { draggable: true, icon }).addTo(map);
          markerInstance.current.on("dragend", (event) => {
            const position = event.target.getLatLng();
            const next = { lat: position.lat, lng: position.lng };
            setCoordinates(next);
            callbacks.current.onCoordinatesChange?.(next);
          });
        }
        setCoordinates({ lat: point.lat, lng: point.lng });
        if (notify) callbacks.current.onCoordinatesChange?.({ lat: point.lat, lng: point.lng });
      };
      if (initialPoint) putMarker(L.latLng(initialPoint.lat, initialPoint.lng), false);
      map.on("click", (event) => putMarker(event.latlng));
      mapInstance.current = map;
      window.setTimeout(() => map.invalidateSize(), 100);
    }).catch(() => setError("Không tải được bản đồ. Kiểm tra kết nối Internet rồi thử lại."));

    return () => {
      disposed = true;
      markerInstance.current = null;
      mapInstance.current = null;
      map?.remove();
    };
  }, [enabled]); // Initial point is captured in the preceding effect when the dialog opens.

  useEffect(() => {
    const map = mapInstance.current;
    if (!map || !coordinates) return;
    import("leaflet").then((L) => {
      const point = L.latLng(coordinates.lat, coordinates.lng);
      map.setView(point, Math.max(map.getZoom(), 15));
      if (markerInstance.current) markerInstance.current.setLatLng(point);
      else {
        const icon = L.divIcon({
          className: "seller-address-marker",
          html: '<span class="seller-address-marker-dot"></span>',
          iconSize: [24, 24],
          iconAnchor: [12, 12],
        });
        markerInstance.current = L.marker(point, { draggable: true, icon }).addTo(map);
        markerInstance.current.on("dragend", (event) => {
          const position = event.target.getLatLng();
          const next = { lat: position.lat, lng: position.lng };
          setCoordinates(next);
          callbacks.current.onCoordinatesChange?.(next);
        });
      }
    });
  }, [coordinates]);

  async function search() {
    if (!query.trim()) return;
    setBusy(true);
    setError("");
    try {
      const params = new URLSearchParams({ format: "jsonv2", addressdetails: "1", limit: "5", q: query.trim() });
      const response = await fetch(`https://nominatim.openstreetmap.org/search?${params}`);
      if (!response.ok) throw new Error("Không tìm được địa chỉ trên bản đồ.");
      const found = await response.json();
      setResults(found);
      if (!found.length) setError("Không có kết quả phù hợp. Hãy thử từ khoá cụ thể hơn hoặc chọn điểm trên bản đồ.");
    } catch (cause) {
      setError(cause.message || "Không tìm được địa chỉ.");
    } finally {
      setBusy(false);
    }
  }

  async function choose(result) {
    const point = { lat: Number(result.lat), lng: Number(result.lon) };
    setCoordinates(point);
    callbacks.current.onCoordinatesChange?.(point);
    callbacks.current.onAddressFound?.(parseMapAddress(result));
    setQuery(result.display_name || "");
    setResults([]);
  }

  async function reverseGeocode() {
    if (!coordinates) {
      setError("Chọn một điểm trên bản đồ trước.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      const params = new URLSearchParams({ format: "jsonv2", addressdetails: "1", lat: String(coordinates.lat), lon: String(coordinates.lng) });
      const response = await fetch(`https://nominatim.openstreetmap.org/reverse?${params}`);
      if (!response.ok) throw new Error("Không lấy được địa chỉ từ vị trí đã chọn.");
      const result = await response.json();
      callbacks.current.onAddressFound?.(parseMapAddress(result));
    } catch (cause) {
      setError(cause.message || "Không lấy được địa chỉ từ vị trí đã chọn.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="space-y-3 rounded-xl border border-slate-200 p-3">
      <div className="flex gap-2">
        <Input
          aria-label="Tìm địa chỉ trên bản đồ"
          value={query}
          onChange={(event) => setQuery(event.target.value)}
          placeholder="Tìm số nhà, đường, phường/xã, quận/huyện, tỉnh/thành"
          onKeyDown={(event) => { if (event.key === "Enter") { event.preventDefault(); search(); } }}
        />
        <Button type="button" variant="secondary" loading={busy} onClick={search}>Tìm</Button>
      </div>
      {results.length > 0 && (
        <div className="max-h-40 space-y-1 overflow-auto rounded-lg border border-slate-200 p-2">
          {results.map((result) => (
            <button key={result.place_id} type="button" className="block w-full rounded-lg p-2 text-left text-sm hover:bg-slate-50" onClick={() => choose(result)}>
              {result.display_name}
            </button>
          ))}
        </div>
      )}
      <div ref={mapNode} className="h-[280px] w-full rounded-lg border border-slate-200 bg-slate-100" />
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span className="text-xs text-slate-500">
          {coordinates ? `Toạ độ: ${coordinates.lat.toFixed(6)}, ${coordinates.lng.toFixed(6)}` : "Chọn kết quả tìm kiếm hoặc bấm lên bản đồ để ghim vị trí."}
        </span>
        <Button type="button" variant="secondary" size="sm" loading={busy} disabled={!coordinates} onClick={reverseGeocode}>
          Điền đủ địa chỉ từ ghim
        </Button>
      </div>
      {error && <Alert tone="warning">{error}</Alert>}
      <p className="text-xs text-slate-500">Bản đồ © OpenStreetMap contributors. Kiểm tra lại các trường sau khi bản đồ điền địa chỉ.</p>
    </div>
  );
}
