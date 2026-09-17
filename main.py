import sqlite3
import os
import base64
import shutil
import uuid
from enum import Enum
from fastapi import FastAPI, UploadFile, File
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

# 2. Initialize the Server App
app = FastAPI(title="Wardrobe Backend API")

# Ensure a folder exists to permanently store the uploaded images
os.makedirs("uploads", exist_ok=True)

# 3. Database Setup (Runs immediately when the server boots)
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

init_db()

# 4. OpenAI Extraction
def analyze_image(image_path: str) -> ClothingItemData:
    client = OpenAI()
    with open(image_path, "rb") as image_file:
        base64_image = base64.b64encode(image_file.read()).decode("utf-8")
        
    response = client.beta.chat.completions.parse(
        model="gpt-4o-mini",
        messages=[
            {
                "role": "user",
                "content": [
                    {"type": "text", "text": "Analyze this clothing item and extract its attributes."},
                    {
                        "type": "image_url",
                        "image_url": {
                            "url": f"data:image/jpeg;base64,{base64_image}",
                            "detail": "low" 
                        }
                    }
                ]
            }
        ],
        response_format=ClothingItemData,
    )
    return response.choices[0].message.parsed

# 5. Database Insert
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
        image_path, data.category.value, data.subcategory, 
        data.primary_color, data.secondary_color, data.pattern, 
        data.formality.value, seasons_str
    ))
    conn.commit()
    conn.close()

# 6. The API Endpoint (What the Android app talks to)
@app.post("/upload-clothing/")
async def upload_clothing(file: UploadFile = File(...)):
    # Give the image a unique name so uploads don't overwrite each other
    unique_filename = f"{uuid.uuid4()}_{file.filename}"
    file_path = f"uploads/{unique_filename}"
    
    # Save the physical image to the server
    with open(file_path, "wb") as buffer:
        shutil.copyfileobj(file.file, buffer)
        
    # Run the AI extraction
    print(f"Analyzing incoming image with OpenAI...")
    metadata = analyze_image(file_path)
    
    # Save the new row to SQLite
    save_to_db(file_path, metadata)
    
    # Send a JSON success message back to the Android app
    return {
        "status": "success", 
        "message": "Clothing item added to wardrobe",
        "saved_path": file_path,
        "extracted_metadata": metadata
    }