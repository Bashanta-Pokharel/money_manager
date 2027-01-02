package com.example.moneymanager;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.widget.ImageView;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class ProfilePhoto {
    private ProfilePhoto() {}

    private static File file(Context context) {
        String uid = SessionManager.getCurrentUserId(context);
        if (uid == null || uid.trim().isEmpty()) {
            return new File(context.getFilesDir(), "profile_photo_guest.jpg");
        }
        String safeUid = uid.replaceAll("[^A-Za-z0-9_-]", "_");
        return new File(context.getFilesDir(), "profile_photo_" + safeUid + ".jpg");
    }

    public static void migrateLegacyPhotoIfMissing(Context context, String uid) {
        if (uid == null || uid.trim().isEmpty()) return;
        File legacy = new File(context.getFilesDir(), "profile_photo.jpg");
        if (!legacy.exists()) return;
        String safeUid = uid.replaceAll("[^A-Za-z0-9_-]", "_");
        File target = new File(context.getFilesDir(), "profile_photo_" + safeUid + ".jpg");
        if (target.exists()) return;
        try (FileInputStream in = new FileInputStream(legacy);
             FileOutputStream out = new FileOutputStream(target)) {
            byte[] buf = new byte[4096];
            int len;
            while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
            legacy.delete();
        } catch (IOException ignored) {}
    }

    public static void migratePhotoBetweenUsers(Context context, String fromUid, String toUid) {
        if (fromUid == null || toUid == null || fromUid.equals(toUid)) return;
        File src = new File(context.getFilesDir(), "profile_photo_" + fromUid.replaceAll("[^A-Za-z0-9_-]", "_") + ".jpg");
        if (!src.exists()) return;
        File dst = new File(context.getFilesDir(), "profile_photo_" + toUid.replaceAll("[^A-Za-z0-9_-]", "_") + ".jpg");
        if (dst.exists()) return;
        try (FileInputStream in = new FileInputStream(src);
             FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[4096];
            int len;
            while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
            src.delete();
        } catch (IOException ignored) {}
    }

    public static void save(Context context, Uri uri) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(input, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw new IOException("Unable to read image.");
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 1;
        while (bounds.outWidth / options.inSampleSize > 1024 || bounds.outHeight / options.inSampleSize > 1024)
            options.inSampleSize *= 2;
        int orientation = ExifInterface.ORIENTATION_NORMAL;
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input != null) {
                orientation = new ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            }
        } catch (IOException ignored) {}
        Bitmap bitmap;
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            bitmap = BitmapFactory.decodeStream(input, null, options);
        }
        if (bitmap == null) throw new IOException("Unable to read image.");
        int rotation = orientation == ExifInterface.ORIENTATION_ROTATE_90 ? 90 :
                orientation == ExifInterface.ORIENTATION_ROTATE_180 ? 180 :
                orientation == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
        if (rotation != 0) {
            Matrix matrix = new Matrix();
            matrix.postRotate(rotation);
            Bitmap rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
            if (rotated != bitmap) bitmap.recycle();
            bitmap = rotated;
        }
        File target = file(context);
        File temporary = new File(context.getFilesDir(), target.getName() + ".tmp");
        try (FileOutputStream output = new FileOutputStream(temporary)) {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output)) throw new IOException("Unable to save image.");
        } finally {
            bitmap.recycle();
        }
        if (target.exists()) target.delete();
        if (!temporary.renameTo(target)) throw new IOException("Unable to save image.");
    }

    public static void show(Context context, ImageView view) {
        if (view == null) return;
        File f = file(context);
        Bitmap image = f.exists() ? BitmapFactory.decodeFile(f.getAbsolutePath()) : null;
        if (image == null) view.setImageResource(R.drawable.ic_person);
        else view.setImageBitmap(image);
    }

    public static void remove(Context context) {
        File f = file(context);
        if (f.exists()) f.delete();
    }
}
