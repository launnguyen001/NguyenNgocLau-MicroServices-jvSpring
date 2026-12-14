const USER_SERVICE_URL =
  process.env.USER_SERVICE_URL || "http://127.0.0.1:8082";
const PRODUCT_SERVICE_URL =
  process.env.PRODUCT_SERVICE_URL || "http://127.0.0.1:8081";
const ORDER_SERVICE_URL =
  process.env.ORDER_SERVICE_URL || "http://127.0.0.1:8085";
const SHIPPING_SERVICE_URL =
  process.env.SHIPPING_SERVICE_URL || "http://127.0.0.1:8083";
const CHAT_SERVICE_URL =
  process.env.CHAT_SERVICE_URL || "http://127.0.0.1:8086";

/** @type {import('next').NextConfig} */
const nextConfig = {
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
  async rewrites() {
    return [
      {
        source: "/api/user/:path*",
        destination: `${USER_SERVICE_URL}/api/v1/:path*`,
      },
      {
        source: "/api/product/:path*",
        destination: `${PRODUCT_SERVICE_URL}/api/v1/:path*`,
      },
      {
        source: "/api/order/:path*",
        destination: `${ORDER_SERVICE_URL}/api/v1/:path*`,
      },
      {
        source: "/api/shipping/:path*",
        destination: `${SHIPPING_SERVICE_URL}/api/v1/:path*`,
      },
      {
        source: "/api/chat/:path*",
        destination: `${CHAT_SERVICE_URL}/api/v1/:path*`,
      },
      {
        source: "/health/order",
        destination: `${ORDER_SERVICE_URL}/actuator/health`,
      },
      {
        source: "/health/shipping",
        destination: `${SHIPPING_SERVICE_URL}/actuator/health`,
      },
      {
        source: "/health/chat",
        destination: `${CHAT_SERVICE_URL}/actuator/health`,
      },
      {
        source: "/health/user",
        destination: `${USER_SERVICE_URL}/actuator/health`,
      },
      {
        // Product Service does not ship spring-boot-starter-actuator, so use a
        // public catalog endpoint as its liveness probe instead.
        source: "/health/product",
        destination: `${PRODUCT_SERVICE_URL}/api/v1/products?size=1`,
      },
    ];
  },
};

export default nextConfig;
