package com.example.aiclosetapp

import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import coil.load
import android.widget.ImageButton

class ClothingAdapter(
    private var items: List<ClothingItem>,
    private val onDeleteClick: (ClothingItem) -> Unit
) : RecyclerView.Adapter<ClothingAdapter.ClothingViewHolder>() {

    class ClothingViewHolder(
        itemView: View
    ) : RecyclerView.ViewHolder(itemView) {

        val name: TextView =
            itemView.findViewById(R.id.tvClothingName)

        val category: TextView =
            itemView.findViewById(R.id.tvClothingCategory)

        val image: ImageView =
            itemView.findViewById(R.id.ivClothingImage)

        val btnDelete: ImageButton =
            itemView.findViewById(R.id.btnDelete)
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): ClothingViewHolder {

        val view =
            LayoutInflater.from(parent.context)
                .inflate(
                    R.layout.item_clothing,
                    parent,
                    false
                )

        return ClothingViewHolder(view)
    }

    override fun onBindViewHolder(
        holder: ClothingViewHolder,
        position: Int
    ) {
        val item = items[position]

        holder.name.text = item.name
        holder.category.text = item.category

        val imageUri = item.imageUri

        if (!imageUri.isNullOrEmpty()) {
            val fullImageUrl = when {
                imageUri.startsWith("http://") || imageUri.startsWith("https://") -> {
                    imageUri
                }
                imageUri.startsWith("/") -> {
                    // If backend returns a relative path starting with '/' (e.g., /images/abc.jpg)
                    "http://192.168.1.159:8000$imageUri"
                }
                else -> {
                    // If backend returns a relative path without leading slash
                    "http://192.168.1.159:8000/$imageUri"
                }
            }

            // Load via Coil
            holder.image.load(fullImageUrl) {
                // Optional: Add a placeholder or error image while loading
                // placeholder(R.drawable.placeholder_image)
                // error(R.drawable.error_image)
            }

        } else if (item.drawableResId != null) {
            holder.image.setImageResource(
                item.drawableResId
            )
        }

        holder.btnDelete.setOnClickListener {
            onDeleteClick(item)
        }
    }

    override fun getItemCount(): Int =
        items.size

    fun updateList(
        newItems: List<ClothingItem>
    ) {

        items = newItems

        notifyDataSetChanged()
    }
}