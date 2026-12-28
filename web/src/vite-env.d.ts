/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_API_BASE_URL?: string;
  readonly VITE_DEMO_MODE?: string;
  readonly VITE_DEMO_PASSWORD?: string;
  readonly VITE_FLOW_LOCAL_APK?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
