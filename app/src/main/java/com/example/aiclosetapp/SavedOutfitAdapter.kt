package com.example.aiclosetapp

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView

import androidx.recyclerview.widget.RecyclerView

import com.example.aiclosetapp.database.ClothingEntity
import com.example.aiclosetapp.database.SavedOutfitEntity

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SavedOutfitAdapter(
    private var outfits: List<SavedOutfitEntity>,
    private var clothingItems: List<ClothingEntity>,
    private val onDeleteClick: (SavedOutfitEntity) -> Unit
) : RecyclerView.Adapter<SavedOutfitAdapter.OutfitViewHolder>() {

    private var clothingMap: Map<Long, ClothingEntity> =
        clothingItems.associateBy { it.id }

    // ---------------------------------------------------------
    // VIEW HOLDER
    // ---------------------------------------------------------

    inner class OutfitViewHolder(itemView: View) :
        RecyclerView.ViewHolder(itemView) {

        val tvOutfitEvent: TextView =
            itemView.findViewById(R.id.tvOutfitEvent)

        val tvOutfitWeather: TextView =
            itemView.findViewById(R.id.tvOutfitWeather)

        val tvOutfitDate: TextView =
            itemView.findViewById(R.id.tvOutfitDate)

        val layoutRegularOutfit: View =
            itemView.findViewById(R.id.layoutRegularOutfit)

        val layoutDressOutfit: View =
            itemView.findViewById(R.id.layoutDressOutfit)

        val ivTop: ImageView =
            itemView.findViewById(R.id.ivTop)

        val ivBottom: ImageView =
            itemView.findViewById(R.id.ivBottom)

        val ivDress: ImageView =
            itemView.findViewById(R.id.ivDress)

        val ivShoes: ImageView =
            itemView.findViewById(R.id.ivShoes)

        val ivOuterwear: ImageView =
            itemView.findViewById(R.id.ivOuterwear)

        val tvTopName: TextView =
            itemView.findViewById(R.id.tvTopName)

        val tvBottomName: TextView =
            itemView.findViewById(R.id.tvBottomName)

        val tvDressName: TextView =
            itemView.findViewById(R.id.tvDressName)

        val tvShoesName: TextView =
            itemView.findViewById(R.id.tvShoesName)

        val tvOuterwearName: TextView =
            itemView.findViewById(R.id.tvOuterwearName)

        val btnDeleteOutfit: Button =
            itemView.findViewById(R.id.btnDeleteOutfit)
    }

    // ---------------------------------------------------------
    // CREATE VIEW HOLDER
    // ---------------------------------------------------------

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): OutfitViewHolder {

        val view =
            LayoutInflater.from(parent.context)
                .inflate(
                    R.layout.item_saved_outfit,
                    parent,
                    false
                )

        return OutfitViewHolder(view)
    }

    // ---------------------------------------------------------
    // BIND OUTFIT
    // ---------------------------------------------------------

    override fun onBindViewHolder(
        holder: OutfitViewHolder,
        position: Int
    ) {

        val outfit = outfits[position]
        val context = holder.itemView.context

        // -----------------------------------------------------
        // EVENT TITLE
        // -----------------------------------------------------

        holder.tvOutfitEvent.text =
            context.getString(
                R.string.saved_outfit_event_title_format,
                outfit.event.uppercase(Locale.getDefault())
            )

        // -----------------------------------------------------
        // WEATHER
        // -----------------------------------------------------

        val formattedTemp = "%.1f".format(outfit.temperature)
        holder.tvOutfitWeather.text =
            context.getString(
                R.string.saved_outfit_temperature_format,
                formattedTemp
            )

        // -----------------------------------------------------
        // DATE
        // -----------------------------------------------------

        holder.tvOutfitDate.text =
            SimpleDateFormat(
                "MMM dd, yyyy",
                Locale.getDefault()
            ).format(Date(outfit.createdAt))

        // -----------------------------------------------------
        // DRESS OR REGULAR OUTFIT
        // -----------------------------------------------------

        if (outfit.dressId != null) {

            holder.layoutRegularOutfit.visibility = View.GONE
            holder.layoutDressOutfit.visibility = View.VISIBLE

            bindClothing(
                outfit.dressId,
                holder.ivDress,
                holder.tvDressName
            )

        } else {

            holder.layoutRegularOutfit.visibility = View.VISIBLE
            holder.layoutDressOutfit.visibility = View.GONE

            bindClothing(
                outfit.topId,
                holder.ivTop,
                holder.tvTopName
            )

            bindClothing(
                outfit.bottomId,
                holder.ivBottom,
                holder.tvBottomName
            )
        }

        // -----------------------------------------------------
        // SHOES
        // -----------------------------------------------------

        bindClothing(
            outfit.shoesId,
            holder.ivShoes,
            holder.tvShoesName
        )

        // -----------------------------------------------------
        // OUTERWEAR
        // -----------------------------------------------------

        bindClothing(
            outfit.outerwearId,
            holder.ivOuterwear,
            holder.tvOuterwearName
        )

        // -----------------------------------------------------
        // DELETE BUTTON
        // -----------------------------------------------------

        holder.btnDeleteOutfit.setOnClickListener {

            onDeleteClick(outfit)
        }
    }

    // ---------------------------------------------------------
    // BIND CLOTHING IMAGE + NAME
    // ---------------------------------------------------------

    private fun bindClothing(
        clothingId: Long?,
        imageView: ImageView,
        textView: TextView
    ) {

        val context = textView.context

        // Reset recycled view state
        imageView.setImageDrawable(null)

        if (clothingId == null) {

            textView.text = context.getString(R.string.ai_value_none)
            return
        }

        val clothing = clothingMap[clothingId]

        if (clothing == null) {

            textView.text = context.getString(R.string.saved_outfit_item_deleted)
            return
        }

        textView.text = clothing.name

        val imageFile = File(clothing.imagePath)

        if (!imageFile.exists()) {
            return
        }

        val bitmap = decodeOrientedBitmap(imageFile.absolutePath)

        if (bitmap != null) {
            imageView.setImageBitmap(bitmap)
        }
    }

    // ---------------------------------------------------------
    // APPLY EXIF ORIENTATION TO BITMAP
    // ---------------------------------------------------------

    private fun decodeOrientedBitmap(imagePath: String): Bitmap? {
        val rawBitmap = BitmapFactory.decodeFile(imagePath) ?: return null

        val orientation = try {
            ExifInterface(imagePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val matrix = Matrix().apply {
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> preScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> preScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    postRotate(90f)
                    preScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    postRotate(270f)
                    preScale(-1f, 1f)
                }
            }
        }

        return if (matrix.isIdentity) {
            rawBitmap
        } else {
            val rotated = Bitmap.createBitmap(
                rawBitmap,
                0,
                0,
                rawBitmap.width,
                rawBitmap.height,
                matrix,
                true
            )
            if (rotated != rawBitmap) {
                rawBitmap.recycle()
            }
            rotated
        }
    }

    // ---------------------------------------------------------
    // ITEM COUNT
    // ---------------------------------------------------------

    override fun getItemCount(): Int = outfits.size

    // ---------------------------------------------------------
    // UPDATE DATA
    // ---------------------------------------------------------

    fun updateData(
        outfits: List<SavedOutfitEntity>,
        clothingItems: List<ClothingEntity>
    ) {

        this.outfits = outfits
        this.clothingItems = clothingItems

        clothingMap =
            clothingItems.associateBy { it.id }

        notifyDataSetChanged()
    }
}