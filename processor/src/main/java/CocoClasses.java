import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The 80 object classes of the COCO dataset that the RF-DETR model was trained on, with the numbers
 * the model uses for them.
 *
 * The model's class output has 91 columns, one per original COCO <em>category id</em>. Those ids run from
 * 1 to 90 with gaps (there is no 12, 26, 29, 30, 45, 66, 68, 69, 71, 83 or 91), so column 17 is "cat"
 * and column 75 is "remote". The ids here are those category ids, not a 0 to 79 position. Column 0
 * and the gap columns never hold a real class.
 *
 * The names and ids were checked against the model itself: on a test photo it reports cats as 17,
 * remotes as 75 and a couch as 63, which are the entries below.
 */
public final class CocoClasses {

    /** The number of columns in the model's class output: category ids 0 to 90. */
    public static final int COLUMNS = 91;

    private static final Map<Integer, String> NAMES = new LinkedHashMap<>();

    /**
     * The vehicle classes the cars mode looks for: bicycle, car, motorcycle, bus and truck (category ids 2,
     * 3, 4, 6 and 8). Trains, boats and aircraft are not included.
     */
    public static final java.util.Set<Integer> VEHICLES = java.util.Collections.unmodifiableSet(
            new java.util.LinkedHashSet<>(java.util.List.of(2, 3, 4, 6, 8)));

    /**
     * The animal classes the animals mode looks for: bird, cat, dog, horse, sheep, cow, elephant, bear,
     * zebra and giraffe (category ids 16 to 25). COCO has no insects, fish or reptiles, so those are
     * not found by this mode.
     */
    public static final java.util.Set<Integer> ANIMALS = java.util.Collections.unmodifiableSet(
            new java.util.LinkedHashSet<>(java.util.List.of(16, 17, 18, 19, 20, 21, 22, 23, 24, 25)));

    static {
        String[] entries = {
            "1=person", "2=bicycle", "3=car", "4=motorcycle", "5=airplane", "6=bus", "7=train", "8=truck",
            "9=boat", "10=traffic light", "11=fire hydrant", "13=stop sign", "14=parking meter", "15=bench",
            "16=bird", "17=cat", "18=dog", "19=horse", "20=sheep", "21=cow", "22=elephant", "23=bear",
            "24=zebra", "25=giraffe", "27=backpack", "28=umbrella", "31=handbag", "32=tie", "33=suitcase",
            "34=frisbee", "35=skis", "36=snowboard", "37=sports ball", "38=kite", "39=baseball bat",
            "40=baseball glove", "41=skateboard", "42=surfboard", "43=tennis racket", "44=bottle",
            "46=wine glass", "47=cup", "48=fork", "49=knife", "50=spoon", "51=bowl", "52=banana", "53=apple",
            "54=sandwich", "55=orange", "56=broccoli", "57=carrot", "58=hot dog", "59=pizza", "60=donut",
            "61=cake", "62=chair", "63=couch", "64=potted plant", "65=bed", "67=dining table", "70=toilet",
            "72=tv", "73=laptop", "74=mouse", "75=remote", "76=keyboard", "77=cell phone", "78=microwave",
            "79=oven", "80=toaster", "81=sink", "82=refrigerator", "84=book", "85=clock", "86=vase",
            "87=scissors", "88=teddy bear", "89=hair drier", "90=toothbrush",
        };
        for (String entry : entries) {
            int split = entry.indexOf('=');
            NAMES.put(Integer.parseInt(entry.substring(0, split)), entry.substring(split + 1));
        }
    }

    private CocoClasses() {
    }

    /**
     * The name of a class.
     *
     * @param categoryId a column of the model's class output (a COCO category id)
     * @return the class name, or null when that id is not a real class (0 and the gaps)
     */
    public static String nameOf(int categoryId) {
        return NAMES.get(categoryId);
    }

    /**
     * Finds a class by name. Case does not matter and an underscore or hyphen counts as a space, so
     * {@code Traffic_Light} finds "traffic light".
     *
     * @param name a class name as a user might type it
     * @return the category id, or -1 when there is no such class
     */
    public static int idOf(String name) {
        String wanted = name.trim().toLowerCase(Locale.ROOT).replace('_', ' ').replace('-', ' ');
        for (Map.Entry<Integer, String> entry : NAMES.entrySet()) {
            if (entry.getValue().equals(wanted)) {
                return entry.getKey();
            }
        }
        return -1;
    }

    /**
     * All 80 class names, in category id order.
     *
     * @return a new list of names
     */
    public static List<String> names() {
        return new ArrayList<>(NAMES.values());
    }
}
