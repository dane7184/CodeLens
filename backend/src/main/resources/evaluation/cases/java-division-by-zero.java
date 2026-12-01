import java.util.List;

public class Statistics {

    public int average(List<Integer> values) {
        int sum = 0;
        for (int value : values) {
            sum += value;
        }
        return sum / values.size();
    }
}
