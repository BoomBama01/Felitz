package com.example.felik.engine

/**
 * Offline protection lists and pattern matchers ensuring Felik NEVER alters
 * proper names, slang, abbreviations, contractions, or intentional expressive spellings.
 */
internal object ProtectedTokens {

    val properNames: Set<String> = setOf(
        // Common international & Indian names + brand/place names
        "rohit", "priya", "arjun", "aarav", "ananya", "diya", "vikram", "neha", "rahul", "kiran",
        "aditya", "sneha", "siddharth", "pooja", "amit", "ravi", "meera", "nikhil", "kavya", "varun",
        "alex", "alexander", "alexis", "alice", "amanda", "amy", "andrew", "anna", "anthony", "ashley",
        "ben", "benjamin", "brandon", "brian", "chloe", "chris", "christian", "claire", "daniel", "david",
        "elena", "elizabeth", "emily", "emma", "ethan", "evan", "felik", "gabriel", "grace", "hannah",
        "henry", "isabella", "jack", "jacob", "james", "jason", "jennifer", "jessica", "john", "jonathan",
        "jordan", "joseph", "joshua", "julia", "justin", "kate", "katherine", "kevin", "laura", "lauren",
        "liam", "logan", "lucas", "lucy", "luke", "madison", "maria", "mark", "mason", "matthew",
        "maya", "megan", "michael", "mia", "nathan", "nicholas", "noah", "oliver", "olivia", "omar",
        "oscar", "owen", "patrick", "paul", "peter", "rachel", "rebecca", "richard", "robert", "ryan",
        "sam", "samantha", "samuel", "sara", "sarah", "scott", "sean", "sebastian", "sophia", "stephen",
        "steven", "taylor", "thomas", "tim", "tyler", "victoria", "william", "zack", "zoe",
        "android", "kotlin", "google", "pixel", "iphone", "linux", "windows", "github", "java",
        "india", "mumbai", "delhi", "bangalore", "bengaluru", "chennai", "hyderabad", "pune", "kolkata",
        "london", "paris", "tokyo", "berlin", "newyork", "california", "seattle", "toronto", "sydney"
    )

    val slangAndInformal: Set<String> = setOf(
        "bruh", "bro", "sis", "fam", "homie", "bestie", "dude", "mate", "pal",
        "rizz", "sus", "vibe", "vibes", "vibing", "lit", "goated", "goat", "lowkey", "highkey",
        "fr", "ngl", "idk", "imo", "imho", "tbh", "smh", "lmao", "lmfao", "lol", "rofl", "omg",
        "wtf", "af", "gg", "wp", "op", "nerf", "buff", "stan", "flex", "ghosted", "salty",
        "cringe", "based", "noob", "bussin", "nocap", "yeet", "yolo", "fomo", "swag", "dope",
        "kinda", "sorta", "gonna", "wanna", "gotta", "lemme", "gimme", "dunno", "yall", "aint",
        "sup", "hey", "hiya", "howdy", "nah", "yep", "yup", "nope", "meh", "oof", "ugh", "yay", "aww",
        "aha", "oops", "whoa", "woah", "hmm", "mhm", "shh", "psst", "brb", "gtg", "ttyl",
        "omw", "rn", "bc", "tho", "thru", "u", "ur", "r", "pls", "plz", "thx", "ty", "np",
        "ik", "ily", "idc", "tmi", "ftw", "irl", "dm", "dms", "selfie", "meme", "memes",
        "chillax", "besties", "broski", "cuz", "dawg", "hella", "legit", "prolly", "totes", "srsly"
    )

    val abbreviationsAndAcronyms: Set<String> = setOf(
        "asap", "fyi", "diy", "faq", "eta", "ceo", "cto", "cfo", "coo", "hr", "pr", "qa",
        "nasa", "fbi", "cia", "nato", "unesco",
        "api", "sdk", "ui", "ux", "url", "uri", "http", "https", "json", "xml", "yaml", "html", "css",
        "sql", "pdf", "csv", "png", "jpg", "webp", "svg", "mp3", "mp4", "zip",
        "cpu", "gpu", "ram", "rom", "ssd", "hdd", "usb", "wifi", "gps", "sim", "pin", "otp", "atm",
        "id", "tv", "ac", "dc", "am", "pm", "min", "sec", "hrs", "mins", "secs", "wk", "wks", "mo", "yr",
        "mon", "tue", "tues", "wed", "thu", "thur", "thurs", "fri", "sat", "sun",
        "jan", "feb", "mar", "apr", "jun", "jul", "aug", "sep", "sept", "oct", "nov", "dec",
        "dr", "mr", "mrs", "ms", "prof", "sr", "jr", "st", "ave", "rd", "blvd", "apt", "dept",
        "approx", "etc", "eg", "ie", "vs", "ok", "okay", "msg", "msgs", "pic", "pics", "vid", "vids",
        "app", "apps", "dev", "devs", "info", "promo", "intro", "outro", "demo", "repo", "repos",
        "admin", "config", "spec", "specs", "docs", "doc", "max", "avg", "std", "est", "ref", "misc",
        "km", "cm", "mm", "kg", "mg", "lb", "lbs", "oz", "ft", "mph", "kph", "gb", "mb", "kb", "tb"
    )

    val contractions: Set<String> = setOf(
        "i'm", "im", "i've", "ive", "i'll", "i'd", "you're", "you've", "you'll", "you'd",
        "he's", "she's", "it's", "we're", "we've", "we'll", "we'd", "they're", "they've",
        "they'll", "they'd", "that's", "there's", "here's", "what's", "who's", "where's",
        "when's", "why's", "how's", "don't", "dont", "doesn't", "doesnt", "didn't", "didnt",
        "can't", "cant", "couldn't", "couldnt", "won't", "wont", "wouldn't", "wouldnt",
        "shouldn't", "shouldnt", "isn't", "isnt", "aren't", "arent", "wasn't", "wasnt",
        "weren't", "werent", "haven't", "havent", "hasn't", "hasnt", "hadn't", "hadnt",
        "mustn't", "let's", "lets"
    )

    private val laughterRegex = Regex("^(ha)+h?$|^h(eh)+e?$|^(lo)+l+$|^l(o)+l+$|^a(h)+a*$|^(hi)+h?$")
    private val elongatedCharRegex = Regex(".*([a-z])\\1{2,}.*")

    fun isIntentionalExpression(lowerCore: String): Boolean {
        if (lowerCore.length < 2) return false
        if (laughterRegex.matches(lowerCore)) return true
        // 3+ repeated identical characters (e.g., "sooooo", "heyyy", "noooo", "yessss", "whaaat")
        if (elongatedCharRegex.matches(lowerCore)) return true
        return false
    }
}
