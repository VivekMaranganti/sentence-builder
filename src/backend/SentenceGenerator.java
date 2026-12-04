package backend;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/*

Written by Vivek Maranganti
Started 10/18/2026

Used AI to generate mock files for use until the MySQL Database is set up.
Prompt: For my capstone project, generate words.csv and bigrams.csv to use as mock files until the database is set up. Just generate the files and give them to me in this chat.

Used AI to learn about .readAllLines()
Prompt: Should I use a scanner to read the files or is there a simpler built in function?

Modified by Dev Sheth
10/19/2026
Added the weighted random sentence generation algorithm (generateWeighted and
pickNextWeighted), the wordIds lookup map, and the readRows helper that removes repeated
file-reading code from loadWords and loadBigrams.
Prompts used by Dev Sheth:
1. "I'm working on the sentence generation algorithms for our Sentence Builder project. What
   are some good algorithm ideas for generating sentences from word and bigram counts, and
   what would a week-by-week plan for researching and building them look like?"
2. "Here is our current sentence generation code. What are some ways a new algorithm can work
   cleanly with our word and bigram data (and the database schema later), and how can I
   organize the existing code without adding extra files?"
*/
public class SentenceGenerator {

    // Mapping of ID's to the words and counts
    private Map<Integer, String> words = new HashMap<>();
    private Map<Integer, Integer> counts = new HashMap<>();
    private Map<Integer, Integer> startCounts = new HashMap<>();
    private Map<Integer, Integer> endCounts = new HashMap<>();

    // Lets us look up a word's ID from the seed word the user types (lowercase)
    private Map<String, Integer> wordIds = new HashMap<>();

    // Which word comes after what
    private Map<Integer, Map<Integer, Integer>> bigrams = new HashMap<>();

    private Random rng = new Random();

    // Loads the word and bigram maps from MySQL.
    public SentenceGenerator(Connection conn) throws SQLException {
        loadWordsFromDb(conn);
        loadBigramsFromDb(conn);
    }

    // Written by Dev Sheth, 11/10/2026, with AI assistance (Claude).
    // Based on the CSV loader by Vivek Maranganti, 10/18/2026, which this replaced.
    // Prompt (Vivek Maranganti): "ok lets work on sentence generation with mock files to mimic the
    // final database, headlessly"
    // Prompt (Dev Sheth): "Now help me to work on sentence generation with mock files to
    // mimic the final database, headlessly"
    private void loadWordsFromDb(Connection conn) throws SQLException {
        String sql = "SELECT word_id, word_text, frequency, start_count, end_count FROM words";
        try (Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                int id = rs.getInt("word_id");
                String text = rs.getString("word_text");
                words.put(id, text);
                wordIds.put(text.toLowerCase(), id);
                counts.put(id, rs.getInt("frequency"));
                startCounts.put(id, rs.getInt("start_count"));
                endCounts.put(id, rs.getInt("end_count"));
            }
        }
    }

    // Written by Dev Sheth, 11/10/2026, with AI assistance (Claude).
    // Based on the CSV loader by Vivek Maranganti, 10/18/2026, which this is built on.
    // Prompt (Vivek Maranganti): "ok lets work on sentence generation with mock files to mimic the
    // final database, headlessly"
    // Prompt (Dev Sheth): "Now help me to work on sentence generation with mock files to
    // mimic the final database, headlessly"
    private void loadBigramsFromDb(Connection conn) throws SQLException {
        String sql = "SELECT previous_word_id, next_word_id, transition_count FROM word_transitions";
        try (Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                bigrams.computeIfAbsent(rs.getInt("previous_word_id"), k -> new HashMap<>())
                        .put(rs.getInt("next_word_id"), rs.getInt("transition_count"));
            }
        }
    }

    // Algorithm 1: Weighted random.
    // Picks one follower of currentId, weighted by its bigram count, so rare
    // followers still show up occasionally. Returns null if it has no followers.
    // Written by Dev Sheth, started 10/19/2026 (earlier generateWeighted loop and
    // this method); modified 11/16/2026, with AI assistance (Claude), so
    // generateSteps() calls it.
    // Contributors: Dev Sheth (algorithm), Vivek Maranganti (bigram map it reads).
    // Prompts used by Dev Sheth:
    // 1. "I'm working on the sentence generation algorithms for our Sentence Builder
    // project. What are some good algorithm ideas for generating sentences from word
    // and bigram counts, and what would a week-by-week plan for researching and
    // building them look like?"
    // 2. "Here is our current sentence generation code. What are some ways a new
    // algorithm can work cleanly with our word and bigram data (and the database
    // schema later), and how can I organize the existing code without adding
    // extra files?"
    private Integer pickNextWeighted(int currentId) {
        Map<Integer, Integer> followers = bigrams.get(currentId);
        if (followers == null || followers.isEmpty()) {
            return null;
        }

        int total = 0;
        for (int count : followers.values()) {
            total += count;
        }

        // Pick a number from 0 to total-1, then walk through the followers
        // until the running sum passes it.
        int target = rng.nextInt(total);
        int running = 0;
        for (Map.Entry<Integer, Integer> e : followers.entrySet()) {
            running += e.getValue();
            if (target < running) {
                return e.getKey();
            }
        }
        return null; // not reachable as long as counts are positive
    }

    // Algorithm 2: Most frequent (greedy). Takes the most common follower that
    // has not already been used in the sentence.
    // Written by Vivek Maranganti and Dev Sheth, 11/03/2026 (this method and the
    // earlier generateMostFrequent loop). Called from generateSteps() since
    // 11/16/2026 (Dev Sheth).
    // Prompt: "okay, lets also do the second generation algorithm. Show me some
    // suggestions"
    private Integer pickMostFrequent(int currentId, List<Integer> used) {
        Map<Integer, Integer> followers = bigrams.get(currentId);
        if (followers == null) {
            return null;
        }
        Integer bestId = null;
        int bestCount = 0;
        for (int followerId : followers.keySet()) {
            if (!used.contains(followerId) && followers.get(followerId) > bestCount) {
                bestId = followerId;
                bestCount = followers.get(followerId);
            }
        }
        return bestId;
    }

    // Written by Dev Sheth, 11/16/2026, with AI assistance (Claude).
    // One word of a generated sentence, with the chance it was picked after the
    // previous word.
    // The first word has a chance of 1.0 (the UI shows it as "start").
    public record Step(String word, double chance) {
    }

    // Builds a sentence and records the chance of each pick, for the Generate page
    // chips.
    // Written by Dev Sheth, 11/16/2026, with AI assistance (Claude). Replaces the
    // earlier generateWeighted loop (Dev Sheth, 10/19/2026) and generateMostFrequent
    // loop (Vivek Maranganti and Dev Sheth, 11/03/2026), which it builds on.
    // Prompt: [Dev Sheth: add the prompt you used on 11/16/2026]
    // algorithm is "Weighted bigram", "Most frequent", or "Random follower".
    public List<Step> generateSteps(String algorithm, String seedWord, int maxLen, boolean stopAtEnd) {
        Integer current = wordIds.get(seedWord.toLowerCase());
        if (current == null) {
            throw new IllegalArgumentException("Unknown word: " + seedWord);
        }

        List<Step> steps = new ArrayList<>();
        List<Integer> used = new ArrayList<>();
        double chance = 1.0;
        while (current != null && steps.size() < maxLen) {
            steps.add(new Step(words.get(current), chance));
            used.add(current);

            // Optionally stop on a word that often ends sentences, after at least 3 words
            if (stopAtEnd && steps.size() >= 3 && endsSentence(current)) {
                break;
            }

            Integer next = switch (algorithm) {
                case "Most frequent" -> pickMostFrequent(current, used);
                case "Random follower" -> pickRandomFollower(current);
                default -> pickNextWeighted(current);
            };
            if (next == null) {
                break;
            }
            chance = followChance(current, next);
            current = next;
        }
        return steps;
    }

    // Stops with probability endCount / count, so words that often end sentences
    // usually do.
    private boolean endsSentence(int id) {
        int total = counts.getOrDefault(id, 0);
        return total > 0 && rng.nextDouble() < (double) endCounts.getOrDefault(id, 0) / total;
    }

    // Algorithm 3: Random follower. Any word that has followed currentId, all
    // equally likely.
    // Written by Dev Sheth, 11/16/2026, with AI assistance (Claude).
    private Integer pickRandomFollower(int currentId) {
        Map<Integer, Integer> followers = bigrams.get(currentId);
        if (followers == null || followers.isEmpty()) {
            return null;
        }
        List<Integer> ids = new ArrayList<>(followers.keySet());
        return ids.get(rng.nextInt(ids.size()));
    }

    // Probability that nextId follows currentId, from the bigram counts.
    private double followChance(int currentId, int nextId) {
        Map<Integer, Integer> followers = bigrams.get(currentId);
        int total = 0;
        for (int count : followers.values()) {
            total += count;
        }
        return (double) followers.get(nextId) / total;
    }

    // A random word to start a sentence with, weighted by how often words start
    // sentences.
    public String randomStartWord() {
        int total = 0;
        for (int count : startCounts.values()) {
            total += count;
        }
        if (total == 0) {
            return null;
        }
        int target = rng.nextInt(total);
        int running = 0;
        for (Map.Entry<Integer, Integer> e : startCounts.entrySet()) {
            running += e.getValue();
            if (target < running) {
                return words.get(e.getKey());
            }
        }
        return null;
    }
}