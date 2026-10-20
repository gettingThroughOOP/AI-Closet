import sqlite3
import os
import base64
import shutil
import uuid
import requests

from enum import Enum
from fastapi import FastAPI, UploadFile, File, Form
from openai import OpenAI
from pydantic import BaseModel, Field

from backend.weather import get_weather
from backend.recommendation import recommend_outfit
from backend.matching import analyze_clothing as classify_clothing_image
from fastapi.staticfiles import StaticFiles

# 1. Define the Data Contract
class CategoryEnum(str, Enum):
    TOP = "top"
    BOTTOM = "bottom"
    OUTERWEAR = "outerwear"
    FOOTWEAR = "footwear"
    ACCESSORY = "accessory"

class SubcategoryEnum(str, Enum):
    T_SHIRT = "t-shirt"
    SHIRT = "shirt"
    HOODIE = "hoodie"
    SWEATER = "sweater"
    JACKET = "jacket"
    COAT = "coat"
    JEANS = "jeans"
    PANTS = "pants"
    SHORTS = "shorts"
    SKIRT = "skirt"
    DRESS = "dress"
    SNEAKERS = "sneakers"
    BOOTS = "boots"

class FormalityEnum(str, Enum):
    CASUAL = "casual"
    SMART_CASUAL = "smart-casual"
    FORMAL = "formal"

class ClothingItemData(BaseModel):
    category: CategoryEnum
    subcategory: SubcategoryEnum

    primary_color: str = "unknown"
    secondary_color: str | None = None

    style: str = "unknown"
    pattern: str = "unknown"
    sleeve_length: str = "none"

    formality: FormalityEnum

    season: list[str] = Field(
        default_factory=lambda: ["spring", "summer", "fall", "winter"]
    )
# 2. Initialize the Server App
app = FastAPI(title="Wardrobe Backend API")

# Ensure the uploads folder exists first
os.makedirs("uploads", exist_ok=True)

# Serve uploaded images
app.mount(
    "/uploads",
    StaticFiles(directory="uploads"),
    name="uploads"
)

class RecommendationRequest(BaseModel):
    latitude: float
    longitude: float
    event: str

class GeocodeRequest(BaseModel):
    city: str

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
            seasons TEXT,
            name TEXT,
            style TEXT DEFAULT 'unknown',
            sleeve_length TEXT DEFAULT 'none'
        )
    """)

    cursor.execute("PRAGMA table_info(clothing)")
    existing_columns = {
        row[1] for row in cursor.fetchall()
    }

    if "style" not in existing_columns:
        cursor.execute(
            "ALTER TABLE clothing ADD COLUMN style TEXT DEFAULT 'unknown'"
        )

    if "sleeve_length" not in existing_columns:
        cursor.execute(
            "ALTER TABLE clothing ADD COLUMN sleeve_length TEXT DEFAULT 'none'"
        )

    conn.commit()
    conn.close()

init_db()

# 4. OpenAI Extraction
# def analyze_image(image_path: str) -> ClothingItemData:
#     client = OpenAI()
#     with open(image_path, "rb") as image_file:
#         base64_image = base64.b64encode(image_file.read()).decode("utf-8")
#
#     response = client.beta.chat.completions.parse(
#         model="gpt-4o-mini",
#         messages=[
#             {
#                 "role": "user",
#                 "content": [
#                     {"type": "text", "text": "Analyze this clothing item and extract its attributes."},
#                     {
#                         "type": "image_url",
#                         "image_url": {
#                             "url": f"data:image/jpeg;base64,{base64_image}",
#                             "detail": "low"
#                         }
#                     }
#                 ]
#             }
#         ],
#         response_format=ClothingItemData,
#     )
#     return response.choices[0].message.parsed

def get_formality(subcategory: str) -> str:

    formality_map = {
        "t-shirt": "casual",
        "shirt": "smart-casual",
        "hoodie": "casual",
        "sweater": "smart-casual",
        "jacket": "smart-casual",
        "coat": "formal",

        "jeans": "casual",
        "pants": "smart-casual",
        "shorts": "casual",
        "skirt": "smart-casual",

        "dress": "formal",

        "sneakers": "casual",
        "boots": "smart-casual"
    }

    return formality_map.get(
        subcategory.lower(),
        "casual"
    )

def analyze_image_local(image_path: str) -> ClothingItemData:

    result = classify_clothing_image(image_path)

    category = result["category"]

    # Match existing database categories
    if result["subcategory"] in ["jacket", "coat", "hoodie"]:
        category = "outerwear"

    elif result["subcategory"] == "dress":
        category = "top"

    return ClothingItemData(
        category=category,
        subcategory=result["subcategory"],
        primary_color=result["color"],
        secondary_color=result["secondary_color"],
        style=result["style"],
        pattern=result["pattern"],
        sleeve_length=result["sleeve_length"],
        formality=result["formality"],
        season=result["season"]
    )

# 5. Database Insert
def save_to_db(
        image_path: str,
        data: ClothingItemData,
        name: str
):
    conn = sqlite3.connect("wardrobe.db")
    cursor = conn.cursor()

    seasons_str = ",".join(data.season)

    cursor.execute("""
        INSERT INTO clothing (
            image_path,
            category,
            subcategory,
            primary_color,
            secondary_color,
            pattern,
            formality,
            seasons,
            name,
            style,
            sleeve_length
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
    """, (
        image_path,
        data.category.value,
        data.subcategory.value,
        data.primary_color,
        data.secondary_color,
        data.pattern,
        data.formality.value,
        seasons_str,
        name,
        data.style,
        data.sleeve_length
    ))

    conn.commit()
    conn.close()

# DB for clothes
def get_closet():
    conn = sqlite3.connect("wardrobe.db")
    conn.row_factory = sqlite3.Row
    cursor = conn.cursor()

    cursor.execute("SELECT * FROM clothing")
    rows = cursor.fetchall()

    conn.close()

    return [dict(row) for row in rows]


@app.post("/analyze-clothing/")
async def analyze_clothing(file: UploadFile = File(...)):

    unique_filename = f"temp_{uuid.uuid4()}_{file.filename}"
    file_path = f"uploads/{unique_filename}"

    with open(file_path, "wb") as buffer:
        shutil.copyfileobj(file.file, buffer)

    try:
        metadata = analyze_image_local(file_path)

        return {
            "status": "success",
            "extracted_metadata": metadata
        }

    finally:
        if os.path.exists(file_path):
            os.remove(file_path)
# 6. The API Endpoint (What the Android app talks to)
@app.post("/upload-clothing/")
async def upload_clothing(
        file: UploadFile = File(...),
        name: str = Form(...),
        category: str = Form(...),
        subcategory: str = Form(...)
):
    unique_filename = f"{uuid.uuid4()}_{file.filename}"
    file_path = f"uploads/{unique_filename}"

    # Save uploaded image
    with open(file_path, "wb") as buffer:
        shutil.copyfileobj(file.file, buffer)

    try:
        # Analyze clothing using CLIP
        metadata = analyze_image_local(file_path)

        # Keep the category and subcategory selected by the user
        metadata.category = CategoryEnum(category)
        metadata.subcategory = SubcategoryEnum(subcategory)

        # Save clothing information to database
        save_to_db(
            file_path,
            metadata,
            name
        )

    except Exception:
        # Remove uploaded image if analysis or saving fails
        if os.path.exists(file_path):
            os.remove(file_path)
        raise

    return {
        "status": "success",
        "message": "Clothing item added to wardrobe",
        "saved_path": file_path,
        "name": name,
        "extracted_metadata": metadata
    }

@app.post("/recommend/")
def get_recommendation(request: RecommendationRequest):

    weather = get_weather(
        request.latitude,
        request.longitude
    )

    closet = get_closet()

    outfit = recommend_outfit(
        weather,
        closet,
        request.event
    )

    return {
        "weather": weather,
        "event": request.event,
        "outfit": outfit
    }

@app.post("/geocode/")
def geocode_city(request: GeocodeRequest):

    url = "https://geocoding-api.open-meteo.com/v1/search"

    params = {
        "name": request.city,
        "count": 5,
        "language": "en",
        "format": "json"
    }

    response = requests.get(url, params=params)
    response.raise_for_status()

    data = response.json()

    results = data.get("results", [])

    if not results:
        return {
            "found": False,
            "results": []
        }

    locations = []

    for item in results:
        locations.append({
            "name": item.get("name"),
            "state": item.get("admin1"),
            "country": item.get("country"),
            "latitude": item.get("latitude"),
            "longitude": item.get("longitude")
        })

    return {
        "found": True,
        "results": locations
    }

@app.get("/clothing/")
def get_clothing():

    conn = sqlite3.connect("wardrobe.db")
    conn.row_factory = sqlite3.Row

    cursor = conn.cursor()

    cursor.execute("""
        SELECT *
        FROM clothing
        ORDER BY id DESC
    """)

    rows = cursor.fetchall()
    conn.close()

    return [dict(row) for row in rows]


"Function for Deleting Clothing in the Wardrobe"
@app.delete("/clothing/{item_id}")
def delete_clothing(item_id: int):
    conn = sqlite3.connect("wardrobe.db")
    cursor = conn.cursor()

    cursor.execute("SELECT image_path FROM clothing WHERE id = ?", (item_id,))
    row = cursor.fetchone()

    if row and row[0]:
        file_path = row[0]
        if os.path.exists(file_path):
            os.remove(file_path)

    cursor.execute("DELETE FROM clothing WHERE id = ?", (item_id,))
    conn.commit()
    conn.close()

    return {"status": "success", "message": f"Item {item_id} deleted"}