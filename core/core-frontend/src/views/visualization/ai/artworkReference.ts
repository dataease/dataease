import { isMaterialReference } from '@/components/material/useMaterialLibrary'

// Mirrors CanvasArtwork. Issuance and an exact plan comparison live on the server.
// Never treat arbitrary static paths, data URIs or model-supplied URLs as offers.
export const isCanvasArtwork = (value: unknown) =>
  typeof value === 'string' &&
  /^\/static-resource\/ai-art-(?:panorama|banner|picture|background|scene)-[0-9a-f]{32}\.(?:svg|jpg|png)$/.test(
    value
  )

export const isArtworkReference = (value: unknown) =>
  isCanvasArtwork(value) || (typeof value === 'string' && isMaterialReference(value))
