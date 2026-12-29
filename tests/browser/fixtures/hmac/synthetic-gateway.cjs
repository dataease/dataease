const {
  randomBytes,
  createCipheriv,
  createPublicKey,
  publicEncrypt,
  constants,
  createHmac,
} = require("node:crypto");
const secret = Buffer.from("synthetic-plugin-hmac-fixture-key");

function envelope(req) {
  const { publicKey, requestId } = req.postDataJSON();
  const wrapping = randomBytes(32),
    iv = randomBytes(12);
  const cipher = createCipheriv("aes-256-gcm", wrapping, iv);
  cipher.setAAD(Buffer.from(`2\n${requestId}\ntrue`));
  const ciphertext = Buffer.concat([
    cipher.update(secret),
    cipher.final(),
    cipher.getAuthTag(),
  ]);
  const key = createPublicKey({
    key: Buffer.from(publicKey, "base64"),
    type: "spki",
    format: "der",
  });
  return {
    version: 2,
    enabled: true,
    requestId,
    iv: iv.toString("base64"),
    ciphertext: ciphertext.toString("base64"),
    encryptedKey: publicEncrypt(
      {
        key,
        padding: constants.RSA_PKCS1_OAEP_PADDING,
        oaepHash: "sha256",
      },
      wrapping
    ).toString("base64"),
  };
}
function validSignature(req, url, headers) {
  const path =
    url.pathname.replace(/\/(casbi|oidcbi)(?=\/de2api(?:\/|$))/, "") +
    url.search;
  const signature = createHmac("sha256", secret)
    .update(
      `dataease-key\n${req.method()} ${path}\nX-Date: ${headers["x-date"]}\n`
    )
    .digest("base64");
  return headers.authorization?.includes(`signature="${signature}"`) || false;
}
module.exports = { envelope, validSignature };
