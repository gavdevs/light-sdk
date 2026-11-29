package android.net;

import android.os.Parcel;
import android.os.Parcelable;
import java.io.File;

/**
 * Test-only stand-in for the platform {@code Uri}, which unit tests cannot
 * instantiate. Only the operations the SDK and its tests use are implemented.
 */
public class Uri implements Parcelable, Comparable<Uri> {
    public static final Uri EMPTY = new Uri("");

    private final String value;

    private Uri(String value) {
        this.value = value;
    }

    public static Uri parse(String value) {
        return new Uri(value);
    }

    public static Uri fromFile(File file) {
        return new Uri("file://" + file.toURI().getRawPath());
    }

    @Override
    public String toString() {
        return value;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Uri && value.equals(((Uri) other).value);
    }

    @Override
    public int hashCode() {
        return value.hashCode();
    }

    @Override
    public int compareTo(Uri other) {
        return value.compareTo(other.value);
    }

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        throw new UnsupportedOperationException("Parceling is unavailable in JVM unit tests");
    }
}
