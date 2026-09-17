import sqlite3
import os
import base64
from enum import Enum
from openai import OpenAI
from pydantic import BaseModel, Field

# 1. Define the Data Contract
class CategoryEnum(str, Enum):
    TOP = "top"
    BOTTOM = "bottom"
    OUTERWEAR = "outerwear"
    FOOTWEAR = "footwear"
    ACCESSORY = "accessory"

class FormalityEnum(str, Enum):
    CASUAL = "casual"
    SMART_CASUAL = "smart-casual"
    FORMAL = "formal"

class ClothingItemData(BaseModel):
    category: CategoryEnum
    subcategory: str = Field(description="Specific garment name, e.g., 'crewneck sweater'")
    primary_color: str = Field(description="Dominant visible color")
    secondary_color: str | None = Field(default=None, description="Accent color if applicable")
    pattern: str = Field(description="'solid', 'striped', 'plaid', etc.")
    formality: FormalityEnum
    season: list[str] = Field(description="Applicable seasons: ['spring', 'summer', 'fall', 'winter']")

# 2. Database Setup
def init_db():
    conn = sqlite3.connect("wardrobe.db")
    cursor = conn.cursor()
    cursor.execute("""
        CREATE TABLE IF NOT EXISTS clothing (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            image_path TEXT,
            category TEXT,
            subcategory TEXT,
            primary_color TEXT,
            secondary_color TEXT,
            pattern TEXT,
            formality TEXT,
            seasons TEXT
        )
    """)
    conn.commit()
    conn.close()

# 3. OpenAI Extraction
def analyze_image(image_path: str) -> ClothingItemData:
    # Automatically picks up OPENAI_API_KEY from your VS Code terminal
    client = OpenAI() 
    
    # OpenAI requires local images to be encoded as a base64 string
    with open(image_path, "rb") as image_file:
        base64_image = base64.b64encode(image_file.read()).decode("utf-8")
    
    # .parse() natively handles Pydantic validation
    response = client.beta.chat.completions.parse(
        model="gpt-4o-mini",
        messages=[
            {
                "role": "user",
                "content": [
                    {
                        "type": "text", 
                        "text": "Analyze this clothing item and extract its attributes."
                    },
                    {
                        "type": "image_url",
                        "image_url": {
                            "url": f"data:image/jpeg;base64,{base64_image}",
                            "detail": "low"  # Locks cost to 85 tokens per image
                        }
                    }
                ]
            }
        ],
        response_format=ClothingItemData,
    )
    
    # Returns the fully validated Pydantic object
    return response.choices[0].message.parsed

# 4. Save to Database
def save_to_db(image_path: str, data: ClothingItemData):
    conn = sqlite3.connect("wardrobe.db")
    cursor = conn.cursor()
    
    seasons_str = ",".join(data.season)
    
    cursor.execute("""
        INSERT INTO clothing (
            image_path, category, subcategory, primary_color, 
            secondary_color, pattern, formality, seasons
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
    """, (
        image_path, 
        data.category.value, 
        data.subcategory, 
        data.primary_color, 
        data.secondary_color, 
        data.pattern, 
        data.formality.value, 
        seasons_str
    ))
    
    conn.commit()
    conn.close()
    print(f"Successfully saved '{image_path}' to the database!")

# 5. Run the Process
if __name__ == "__main__":
    init_db()
    
    test_image = "test_shirt.jpg"
    
    if os.path.exists(test_image):
        print(f"Analyzing {test_image} with OpenAI (Low Detail mode)...")
        metadata = analyze_image(test_image)
        save_to_db(test_image, metadata)
    else:
        print(f"Please drop an image named '{test_image}' into your VS Code folder.")