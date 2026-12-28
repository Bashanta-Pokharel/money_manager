package com.example.moneymanager;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.widget.ImageView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class ProfilePhoto {
    private ProfilePhoto() {}
    private static File file(Context context) { return new File(context.getFilesDir(), "profile_photo.jpg"); }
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
            orientation = new ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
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
        File temporary = new File(context.getFilesDir(), "profile_photo.tmp");
        try (FileOutputStream output = new FileOutputStream(temporary)) {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output)) throw new IOException("Unable to save image.");
        } finally { bitmap.recycle(); }
        if (!temporary.renameTo(file(context))) throw new IOException("Unable to save image.");
    }
    public static void show(Context context, ImageView view) {
        Bitmap image = BitmapFactory.decodeFile(file(context).getAbsolutePath());
        if (image == null) view.setImageResource(R.drawable.ic_person);
        else view.setImageBitmap(image);
    }
    public static void remove(Context context) { file(context).delete(); }
}
