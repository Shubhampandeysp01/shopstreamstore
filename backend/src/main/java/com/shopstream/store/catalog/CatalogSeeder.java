package com.shopstream.store.catalog;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.List;

@Component
@Order(1)
public class CatalogSeeder implements CommandLineRunner {
    private final ProductRepository repository;

    public CatalogSeeder(ProductRepository repository) { this.repository = repository; }

    @Override
    @Transactional
    public void run(String... args) {
        List<Product> seed = List.of(
            product("001", "ELEC-001", "Wireless Earbuds Pro", "In-ear ANC for travel and transit",
                "Compact true wireless earbuds with active noise cancellation, ideal for commuting, podcasts, and hands-free calls on the go.",
                Category.ELECTRONICS, "79.99", 45, "audio,commute,wireless", "earbuds"),
            product("002", "ELEC-002", "USB-C Hub 7-Port", "Desk expansion for laptops",
                "Seven-port USB-C hub for monitors, keyboards, and peripherals — stays on the desk, not in your pocket.",
                Category.ELECTRONICS, "34.99", 120, "desk,laptop,usb", "hub"),
            product("004", "APP-002", "Running Shorts — Navy", "Lightweight training shorts",
                "Breathable running shorts with inner brief, built for marathon training, gym sessions, and outdoor jogging.",
                Category.APPAREL, "39.99", 55, "running,athletic,gift", "shorts"),
            product("005", "HOME-001", "Ceramic Pour-Over Set", "Slow coffee at home",
                "Hand drip pour-over kit with carafe and filters — morning ritual, weekend brunch, artisan coffee without a machine.",
                Category.HOME, "49.99", 22, "coffee,kitchen,ritual", "coffee"),
            product("007", "ELEC-003", "Portable Charger 20K", "High-capacity power bank",
                "20000mAh portable battery — pairs well with phones and earbuds on long trips; USB-C in/out.",
                Category.ELECTRONICS, "44.99", 18, "travel,power,accessory", "charger"),
            product("008", "APP-003", "Hoodie — Heather Grey", "Casual layer for cool runs",
                "Mid-weight hoodie for post-workout warmth, weekend errands, and gifts for active friends.",
                Category.APPAREL, "54.99", 30, "apparel,gift,running", "hoodie"),
            product("009", "ELEC-004", "Pocket USB-C Hub", "Four ports in a compact travel format",
                "Palm-sized adapter adds HDMI and USB ports to a laptop or tablet while traveling, with a short integrated cable.",
                Category.ELECTRONICS, "24.99", 34, "travel,laptop,usb,compact", "pocket-hub"),
            product("010", "ELEC-005", "Braided USB-C Cable", "Durable charging lead",
                "A two-meter braided power and data cable for phones, earbuds, and portable battery packs.",
                Category.ELECTRONICS, "12.99", 85, "power,charging,accessory", "cable"),
            product("011", "ELEC-006", "Travel Audio Case", "Protective pocket-sized pouch",
                "A padded zippered case keeps small headphones, charging cables and adapters tidy during trips.",
                Category.ELECTRONICS, "16.99", 29, "travel,audio,accessory", "case"),
            product("012", "APP-004", "Performance Running Socks", "Cushioned moisture-wicking socks",
                "Breathable athletic socks with targeted arch support for distance training, walking and daily exercise.",
                Category.APPAREL, "15.99", 60, "running,athletic,socks", "socks"),
            product("013", "APP-005", "Reflective Running Belt", "Hands-free storage on the move",
                "A slim stretch waist pack for keys and a phone during outdoor training, with reflective detailing for dusk.",
                Category.APPAREL, "22.99", 26, "running,outdoors,accessory", "belt"),
            product("014", "HOME-002", "Insulated Steel Bottle", "Cold drinks for hours",
                "Vacuum insulated reusable water bottle for gym sessions, hikes, office desks and travel.",
                Category.HOME, "29.99", 33, "hydration,fitness,travel", "bottle"),
            product("015", "HOME-003", "Pour-Over Paper Filters", "100 unbleached filters",
                "Cone-shaped disposable papers fit standard ceramic coffee drippers for clean, smooth extraction.",
                Category.HOME, "9.99", 80, "coffee,filter,accessory", "filters"),
            product("016", "HOME-004", "Manual Coffee Grinder", "Adjustable ceramic burr grinder",
                "Hand-crank grinder for fresh beans with consistent adjustable grind size suitable for filter brewing.",
                Category.HOME, "32.99", 19, "coffee,brewing,kitchen", "grinder"),
            product("017", "HOME-005", "Stoneware Mug", "Hand-glazed everyday cup",
                "A simple matte ceramic mug for hot drinks at home or at the office, with a comfortable rounded handle.",
                Category.HOME, "18.99", 26, "coffee,tea,kitchen", "mug"),
            product("018", "ELEC-007", "Silent Wireless Mouse", "Comfortable quiet clicks",
                "Compact ergonomic wireless mouse for a laptop, home office desk and shared workspaces.",
                Category.ELECTRONICS, "25.99", 40, "desk,office,wireless", "mouse"),
            product("019", "HOME-006", "Desk Cable Organizer", "Keep cords in their place",
                "Flexible silicone clips organize charging leads and computer peripheral cables across a desk.",
                Category.HOME, "11.99", 52, "desk,office,accessory", "organizer"),
            product("020", "ELEC-008", "Aluminium Laptop Stand", "Elevate your workspace",
                "Angled desktop stand raises a laptop screen for a comfortable, uncluttered workstation.",
                Category.ELECTRONICS, "39.99", 0, "desk,laptop,office", "stand")
        );
        for (Product product : seed) {
            if (!repository.existsById(product.getId())) repository.save(product);
        }
    }

    private Product product(String id, String sku, String name, String shortDescription, String description,
                            Category category, String price, int stock, String tags, String image) {
        return new Product("PRD-" + id, "SKU-" + sku, name, shortDescription, description, category,
                new BigDecimal(price), stock, tags, "/products/" + image + ".webp");
    }
}
