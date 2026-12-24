import { Directory, Filesystem } from "@capacitor/filesystem";
import { Share } from "@capacitor/share";

const FOLDER = "invoices";

async function toBase64(blob) {
  const bytes = new Uint8Array(await blob.arrayBuffer());
  let binary = "";
  for (let start = 0; start < bytes.length; start += 0x8000) {
    binary += String.fromCharCode(...bytes.subarray(start, start + 0x8000));
  }
  return btoa(binary);
}

/** The phone's HTTP client can't take a FormData object, so this lists its parts and picks the boundary itself. */
export async function toNativeFormData(formData) {
  const data = [];
  for (const [key, value] of formData.entries()) {
    data.push(typeof value === "string"
      ? { key, type: "string", value }
      : {
        key,
        type: "base64File",
        value: await toBase64(value),
        contentType: value.type || "application/octet-stream",
        // Android's client garbles other characters in the name.
        fileName: value.name.replace(/[^\x20-\x7e]|["\\]/g, "_"),
      });
  }
  const boundary = `centrix-${crypto.randomUUID()}`;
  return { data, headers: { "Content-Type": `multipart/form-data; boundary=${boundary}` } };
}

/** Offers a downloaded file in the phone's share sheet, where people can open, save or send it. */
export async function openFile(filename, base64) {
  // The share sheet may still be reading the file when it closes, so older files are removed before the next one.
  await Filesystem.rmdir({ directory: Directory.Cache, path: FOLDER, recursive: true }).catch(() => {});
  const { uri } = await Filesystem.writeFile({
    directory: Directory.Cache,
    path: `${FOLDER}/${filename.replace(/[/\\:*?"<>|%#]/g, "_")}`,
    data: base64,
    recursive: true,
  });
  try {
    await Share.share({ files: [uri] });
  } catch (error) {
    if (!/cancel/i.test(error.message)) throw new Error("The document could not be opened on this phone.");
  }
}
