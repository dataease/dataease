import { measurePixels } from './referencePixels'

self.onmessage = (event: MessageEvent<{ image: ImageData; structural: boolean }>) => {
  const { image, structural } = event.data
  self.postMessage(measurePixels(image, structural))
}
