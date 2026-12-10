package io.github.drtron1c.cloudphotos.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.exp

/** What Visual Look Up found in a photo: what it is, and what kind of thing (Animal, Plant…). */
class LookUpResult(val name: String, val kind: String, val confidence: Float)

/**
 * Visual Look Up, on this device: the photo's Smart Search fingerprint compared with a list of
 * things the model knows — animals, plants and flowers, food, landmarks, artworks — and named
 * only when one clearly stands out. Nothing is sent anywhere; Hidden and Recently Deleted photos
 * aren't in the index, so they're never looked up.
 */
class LookUp(private val smart: SmartSearch) {
    private val lock = Mutex()
    private var labels: List<FloatArray>? = null

    suspend fun find(id: String): LookUpResult? = withContext(Dispatchers.Default) {
        val e = smart.index()[id] ?: return@withContext null
        val q = lock.withLock {
            labels ?: THINGS.map { smart.model().embedText(it.prompt) }.also { labels = it }
        }
        // Softmax over the list (CLIP's scale): a clear winner, and not one of the "everyday" ones.
        val sims = FloatArray(q.size) { e.similarity(q[it]) }
        val top = sims.maxOrNull() ?: return@withContext null
        var sum = 0.0
        for (s in sims) sum += exp(100.0 * (s - top))
        var best = 0
        for (i in sims.indices) if (sims[i] > sims[best]) best = i
        val p = (1.0 / sum).toFloat()
        val thing = THINGS[best]
        if (thing.kind == "-" || p < MIN_CONFIDENCE || top < MIN_SIMILARITY) null
        else LookUpResult(thing.name, thing.kind, p)
    }

    private class Thing(val name: String, val kind: String, val prompt: String)

    companion object {
        private const val MIN_CONFIDENCE = 0.4f
        private const val MIN_SIMILARITY = 0.2f

        private fun things(kind: String, template: String, vararg names: String) =
            names.map { Thing(it, kind, template.replace("%", it.lowercase())) }

        private val THINGS: List<Thing> = buildList {
            addAll(things("Animal", "a photo of a %, a type of dog.",
                "Labrador Retriever", "Golden Retriever", "German Shepherd", "Bulldog", "French Bulldog", "Beagle", "Poodle",
                "Dachshund", "Chihuahua", "Pug", "Border Collie", "Siberian Husky", "Boxer", "Rottweiler", "Yorkshire Terrier",
                "Shih Tzu", "Cocker Spaniel", "Dalmatian", "Great Dane", "Corgi", "Pomeranian", "Jack Russell Terrier",
                "Staffordshire Bull Terrier", "Greyhound", "Whippet", "Doberman", "Bernese Mountain Dog", "Cavalier King Charles Spaniel",
                "Maltese", "Shiba Inu", "Samoyed", "Akita", "Australian Shepherd", "Cockapoo", "Labradoodle"))
            addAll(things("Animal", "a photo of a %, a type of cat.",
                "Maine Coon", "Siamese cat", "Persian cat", "British Shorthair", "Ragdoll", "Bengal cat", "Sphynx cat",
                "Tabby cat", "Black cat", "Ginger cat", "Tuxedo cat", "Calico cat"))
            addAll(things("Animal", "a photo of a %, a type of bird.",
                "Robin", "Blue Tit", "Sparrow", "Pigeon", "Seagull", "Swan", "Duck", "Goose", "Parrot", "Budgerigar",
                "Owl", "Eagle", "Hawk", "Flamingo", "Peacock", "Penguin", "Hummingbird", "Crow", "Magpie", "Kingfisher",
                "Heron", "Pelican", "Chicken", "Woodpecker", "Cockatoo"))
            addAll(things("Animal", "a photo of a %, a type of animal.",
                "Horse", "Cow", "Sheep", "Goat", "Pig", "Donkey", "Rabbit", "Hamster", "Guinea Pig", "Squirrel", "Fox",
                "Deer", "Hedgehog", "Lion", "Tiger", "Elephant", "Giraffe", "Zebra", "Bear", "Panda", "Koala", "Kangaroo",
                "Monkey", "Gorilla", "Dolphin", "Whale", "Seal", "Shark", "Turtle", "Tortoise", "Lizard", "Snake", "Frog",
                "Goldfish", "Jellyfish", "Octopus", "Crab", "Butterfly", "Bee", "Ladybird", "Dragonfly", "Spider", "Snail", "Camel",
                "Alpaca", "Llama", "Otter", "Raccoon", "Wolf", "Leopard", "Cheetah", "Rhinoceros", "Hippopotamus"))
            addAll(things("Plant", "a photo of %, a type of flower.",
                "Rose", "Tulip", "Sunflower", "Daisy", "Lily", "Orchid", "Lavender", "Daffodil", "Bluebell", "Poppy",
                "Hydrangea", "Peony", "Cherry Blossom", "Magnolia", "Lotus", "Chrysanthemum", "Carnation", "Iris",
                "Marigold", "Hibiscus", "Dandelion", "Bougainvillea", "Geranium", "Camellia", "Jasmine", "Wisteria",
                "Foxglove", "Snowdrop", "Crocus", "Dahlia", "Gerbera", "Lilac", "Morning Glory", "Water Lily", "Azalea"))
            addAll(things("Plant", "a photo of a %, a type of plant.",
                "Cactus", "Succulent", "Aloe Vera", "Monstera", "Snake Plant", "Fern", "Bamboo", "Bonsai", "Ivy",
                "Palm Tree", "Oak Tree", "Pine Tree", "Birch Tree", "Willow Tree", "Maple Tree", "Olive Tree",
                "Christmas Tree", "Moss", "Mushroom", "Basil", "Mint", "Rosemary", "Peace Lily", "Spider Plant"))
            addAll(things("Food", "a photo of %, a type of food.",
                "Pizza", "Burger", "Sushi", "Ramen", "Pasta", "Spaghetti Bolognese", "Lasagne", "Curry", "Fish and Chips",
                "Full English Breakfast", "Pancakes", "Waffles", "Croissant", "Salad", "Steak", "Roast Dinner", "Tacos",
                "Burrito", "Dumplings", "Fried Rice", "Pad Thai", "Paella", "Kebab", "Gyros", "Souvlaki", "Moussaka",
                "Greek Salad", "Falafel", "Hummus", "Ice Cream", "Cake", "Cupcake", "Doughnut", "Chocolate", "Cheesecake",
                "Tiramisu", "Macarons", "Sandwich", "Hot Dog", "Fried Chicken", "Bagel", "Avocado Toast", "Smoothie",
                "Coffee", "Cappuccino", "Tea", "Cocktail", "Beer", "Wine", "Strawberries", "Bananas", "Apples", "Oranges",
                "Grapes", "Watermelon", "Pineapple", "Cheese", "Bread", "Soup", "Noodles", "Dim Sum", "Burrata", "Risotto"))
            addAll(things("Landmark", "a photo of %, a famous landmark.",
                "the Eiffel Tower", "Big Ben", "Tower Bridge", "the London Eye", "Buckingham Palace", "Stonehenge",
                "the Colosseum", "the Leaning Tower of Pisa", "St Peter's Basilica", "the Trevi Fountain", "the Acropolis",
                "the Parthenon", "Santorini", "the Sagrada Familia", "the Statue of Liberty", "the Empire State Building",
                "the Golden Gate Bridge", "Times Square", "the Grand Canyon", "Niagara Falls", "the Sydney Opera House",
                "the Taj Mahal", "the Great Wall of China", "Mount Fuji", "the Pyramids of Giza", "the Burj Khalifa",
                "Machu Picchu", "Christ the Redeemer", "the Brandenburg Gate", "Neuschwanstein Castle", "the Arc de Triomphe",
                "Notre-Dame de Paris", "the Louvre", "the Kremlin", "Angkor Wat", "Petra", "the Hollywood Sign",
                "Edinburgh Castle", "the Shard", "Windsor Castle", "the Blue Mosque", "Hagia Sophia", "Dubrovnik Old Town",
                "the Atomium", "the Little Mermaid statue", "the Matterhorn", "Mount Everest", "the Northern Lights"))
            addAll(things("Art", "a photo of %.",
                "a painting", "a sculpture", "a statue", "a mural", "street art graffiti", "a stained glass window",
                "a mosaic", "an ancient Greek statue", "an oil painting in a gallery", "a watercolour painting"))
            // Everyday photos: when one of these wins, there's nothing to look up.
            addAll(listOf(
                "a photo of a person", "a photo of people", "a selfie", "a group photo", "a screenshot", "a document",
                "a photo of a room", "a photo of a street", "a photo of a car", "a photo of a building", "a photo of a city",
                "a landscape", "a beach", "the sea", "the sky", "a photo of a house", "a photo of a desk", "a photo of a computer",
                "a photo of a phone", "a photo of clothes", "a photo of shoes", "a photo of a television", "a photo of text",
                "a blurry photo", "a dark photo", "a photo of a road", "a photo of a shop", "a photo of a restaurant",
            ).map { Thing(it, "-", it) })
        }
    }
}
